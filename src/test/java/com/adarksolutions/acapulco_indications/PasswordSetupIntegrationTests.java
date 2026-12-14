package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.net.URI;
import java.net.http.*;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.jayway.jsonpath.JsonPath;
import com.adarksolutions.acapulco_indications.repository.*;
import com.adarksolutions.acapulco_indications.security.TokenService;
import com.adarksolutions.acapulco_indications.service.InvitationMailer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.invitation.public-url=http://localhost:3000")
class PasswordSetupIntegrationTests {
    @LocalServerPort int port;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired PasswordSetupInvitationRepository invitations;
    @MockitoBean InvitationMailer mailer;
    private final HttpClient client = HttpClient.newHttpClient();
    private static final String PASSWORD = "a-long-personal-password-123";
    private record Invitation(UUID userId, String email, String token) {}

    @Test
    void sendsSingleUseLinkStoresOnlyHashAndAllowsLoginWithChosenPassword() throws Exception {
        var invite = create();
        var stored = invitations.findById(invite.userId()).orElseThrow();
        assertThat(stored.getTokenHash()).isEqualTo(TokenService.digest(invite.token()));
        assertThat(stored.getTokenHash()).isNotEqualTo(invite.token());
        assertThat(setPassword(invite.token(), PASSWORD).statusCode()).isEqualTo(204);
        assertThat(setPassword(invite.token(), PASSWORD).statusCode()).isEqualTo(400);
        assertThat(invitations.findById(invite.userId()).orElseThrow().getConsumedAt()).isNotNull();
        var login = send("POST", "/auth/login", "{\"email\":\"" + invite.email() + "\",\"password\":\"" + PASSWORD + "\"}", false);
        assertThat(login.statusCode()).isEqualTo(200);
        var audit = send("GET", "/audit-logs?resource=users&resourceId=" + invite.userId() + "&action=SET_PASSWORD", null, true);
        assertThat(audit.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(audit.body(), "$.content[0].actorEmail")).isEqualTo(invite.email());
        assertThat((Boolean) JsonPath.read(audit.body(), "$.content[0].credentialsChanged")).isTrue();
        assertThat(audit.body()).doesNotContain(PASSWORD, invite.token(), stored.getTokenHash());
    }

    @Test
    void rejectsExpiredLinksWeakPasswordsAndReplayWithoutChangingCredentials() throws Exception {
        var invite = create();
        String original = users.findById(invite.userId()).orElseThrow().getPasswordHash();
        assertThat(setPassword(invite.token(), "short").statusCode()).isEqualTo(400);
        var stored = invitations.findById(invite.userId()).orElseThrow();
        stored.setExpiresAt(Instant.now().minusSeconds(1)); invitations.saveAndFlush(stored);
        assertThat(setPassword(invite.token(), PASSWORD).statusCode()).isEqualTo(400);
        assertThat(users.findById(invite.userId()).orElseThrow().getPasswordHash()).isEqualTo(original);
    }

    @Test
    void resendRequiresSuperadminRotatesTheLinkAndDoesNotResetEstablishedPasswords() throws Exception {
        var invite = create();
        String path = "/user-management/" + invite.userId() + "/invitation";
        assertThat(send("POST", path, null, false).statusCode()).isEqualTo(401);
        assertThat(send("POST", path, null, true).statusCode()).isEqualTo(429);
        var stored = invitations.findById(invite.userId()).orElseThrow();
        stored.setSentAt(Instant.now().minusSeconds(120)); invitations.saveAndFlush(stored);
        assertThat(send("POST", path, null, true).statusCode()).isEqualTo(204);
        var links = ArgumentCaptor.forClass(String.class);
        verify(mailer, times(2)).send(eq(invite.email()), anyString(), links.capture(), eq(24L));
        String replacement = URI.create(links.getAllValues().getLast()).getFragment().substring("token=".length());
        assertThat(setPassword(invite.token(), PASSWORD).statusCode()).isEqualTo(400);
        assertThat(setPassword(replacement, PASSWORD).statusCode()).isEqualTo(204);
        assertThat(send("POST", path, null, true).statusCode()).isEqualTo(400);
        assertThat(send("POST", path, null, true).body()).doesNotContain(PASSWORD);
    }

    @Test
    void onlyOneConcurrentCompletionCanSucceed() throws Exception {
        var invite = create();
        var first = CompletableFuture.supplyAsync(() -> complete(invite.token()));
        var second = CompletableFuture.supplyAsync(() -> complete(invite.token()));
        assertThat(java.util.List.of(first.get(), second.get())).containsExactlyInAnyOrder(204, 400);
    }

    @Test
    void disabledOrChangedAccountsCannotUseAnOldInvitation() throws Exception {
        var invite = create();
        var user = users.findById(invite.userId()).orElseThrow();
        user.setActive(false); users.saveAndFlush(user);
        assertThat(setPassword(invite.token(), PASSWORD).statusCode()).isEqualTo(400);
        user.setActive(true); user.setEmail("changed-" + UUID.randomUUID() + "@example.com"); users.saveAndFlush(user);
        assertThat(setPassword(invite.token(), PASSWORD).statusCode()).isEqualTo(400);
        user.setEmail(invite.email()); user.setPasswordHash("a-new-credential-fingerprint"); users.saveAndFlush(user);
        assertThat(setPassword(invite.token(), PASSWORD).statusCode()).isEqualTo(400);
    }

    @Test
    void failedEmailRollsBackAccountProfileRolesAndInvitation() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No se pudo enviar la invitación."))
                .when(mailer).send(anyString(), anyString(), anyString(), anyLong());
        String email = "failed-" + UUID.randomUUID() + "@example.com";
        long count = invitations.count();
        var response = register(email);
        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(users.findByEmailIgnoreCase(email)).isEmpty();
        assertThat(invitations.count()).isEqualTo(count);
    }

    private Invitation create() throws Exception {
        String email = "invite-" + UUID.randomUUID() + "@example.com";
        var response = register(email);
        assertThat(response.statusCode()).withFailMessage(response.body()).isEqualTo(201);
        assertThat(response.body()).doesNotContain("token", "passwordHash");
        assertThat((Boolean) JsonPath.read(response.body(), "$.invitationPending")).isTrue();
        var link = ArgumentCaptor.forClass(String.class);
        verify(mailer).send(eq(email), eq("Ana"), link.capture(), eq(24L));
        var uri = URI.create(link.getValue());
        assertThat(uri.getPath()).isEqualTo("/crear-contrasena");
        assertThat(uri.getQuery()).isNull();
        return new Invitation(UUID.fromString(JsonPath.read(response.body(), "$.id")), email, uri.getFragment().substring("token=".length()));
    }

    private HttpResponse<String> register(String email) throws Exception {
        var role = roles.findByName("ADMIN").orElseThrow().getId();
        return send("POST", "/user-management", "{\"firstName\":\"Ana\",\"lastName\":\"Vargas\",\"email\":\"" + email + "\",\"roleIds\":[\"" + role + "\"]}", true);
    }
    private int complete(String token) {
        try { return setPassword(token, PASSWORD).statusCode(); } catch (Exception exception) { throw new RuntimeException(exception); }
    }
    private HttpResponse<String> setPassword(String token, String password) throws Exception {
        return send("POST", "/auth/password-setup", "{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}", false);
    }
    private HttpResponse<String> send(String method, String path, String body, boolean admin) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .header("Content-Type", "application/json");
        if (admin) builder.header("Authorization", "Basic " + Base64.getEncoder().encodeToString("api-test@example.com:test-admin-password".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
}
