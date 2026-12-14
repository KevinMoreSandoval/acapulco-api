package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.adarksolutions.acapulco_indications.entity.User;
import com.adarksolutions.acapulco_indications.entity.Role;
import com.adarksolutions.acapulco_indications.entity.UserRole;
import com.adarksolutions.acapulco_indications.repository.AccessTokenRepository;
import com.adarksolutions.acapulco_indications.repository.UserRepository;
import com.adarksolutions.acapulco_indications.repository.RoleRepository;
import com.adarksolutions.acapulco_indications.repository.UserRoleRepository;
import com.adarksolutions.acapulco_indications.security.Permission;
import com.adarksolutions.acapulco_indications.security.TokenService;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.auth.basic-enabled=false")
class LoginIntegrationTests {
    @Autowired com.adarksolutions.acapulco_indications.repository.UserProfileRepository profiles;
    private static final String PASSWORD = "test-login-password-123";
    @LocalServerPort int port;
    @Autowired UserRepository users;
    @Autowired AccessTokenRepository tokens;
    @Autowired PasswordEncoder encoder;
    @Autowired RoleRepository roles;
    @Autowired UserRoleRepository assignments;
    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void currentUserIncludesOwnProfileWithoutRequiringManagementPermissions() throws Exception {
        User user = account(true);
        var profile = new com.adarksolutions.acapulco_indications.entity.UserProfile();
        profile.setUser(user);
        profile.setFirstName("Ana");
        profile.setLastName("Vargas");
        profile.setProfileImageUrl("https://example.com/profile.jpg");
        profile.setDocumentNumber("private-document");
        profile.setPhoneNumber("private-phone");
        profiles.saveAndFlush(profile);
        String token = token(login(user.getEmail(), PASSWORD));
        var me = send("GET", "/auth/me", null, "Bearer " + token);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(me.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
        assertThat((String) JsonPath.read(me.body(), "$.firstName")).isEqualTo("Ana");
        assertThat((String) JsonPath.read(me.body(), "$.lastName")).isEqualTo("Vargas");
        assertThat((String) JsonPath.read(me.body(), "$.profileImageUrl")).isEqualTo("https://example.com/profile.jpg");
        assertThat(me.body()).doesNotContain("private-document", "private-phone", "passwordHash", "documentNumber");
        assertThat(send("GET", "/users/" + user.getId() + "/profile", null, "Bearer " + token).statusCode()).isEqualTo(403);
    }

    @Test
    void checksCurrentRolesAndPermissionsForEachRequestAndPreservesSuperAdminRestrictions() throws Exception {
        User user = account(true);
        String token = token(login(user.getEmail(), PASSWORD));
        var role = new Role();
        role.setName("LOGIN_" + UUID.randomUUID().toString().substring(0, 8));
        role.setDescription("Rol de prueba de login");
        role.setPermissions(Set.of(Permission.USERS_READ));
        role = roles.save(role);
        var assignment = new UserRole();
        assignment.setRole(role);
        assignment.setUser(user);
        assignment = assignments.save(assignment);
        var me = send("GET", "/auth/me", null, "Bearer " + token);
        assertThat(JsonPath.<List<String>>read(me.body(), "$.roles"))
                .containsExactly(role.getName());
        assertThat(JsonPath.<List<String>>read(me.body(), "$.permissions"))
                .containsExactly("USERS_READ");
        assertThat(send("GET", "/users", null, "Bearer " + token).statusCode()).isEqualTo(403);
        assignments.delete(assignment);
        me = send("GET", "/auth/me", null, "Bearer " + token);
        assertThat((java.util.List<?>) JsonPath.read(me.body(), "$.roles")).isEmpty();
        assertThat((java.util.List<?>) JsonPath.read(me.body(), "$.permissions")).isEmpty();

        String admin = token(login("api-test@example.com", "test-admin-password"));
        assertThat(send("GET", "/users", null, "Bearer " + admin).statusCode()).isEqualTo(200);
    }

    @Test
    void documentsBearerLoginWithoutAdvertisingDisabledBasicAuthentication() throws Exception {
        var response = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v3/api-docs"))
                .GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(response.body(), "$.components.securitySchemes.bearerAuth.scheme"))
                .isEqualTo("bearer");
        assertThat(response.body()).doesNotContain("basicAuth");
        assertThat((java.util.List<?>) JsonPath.read(response.body(), "$.paths['/api/v1/auth/login'].post.security"))
                .isEmpty();
    }

    @Test
    void logsInWithNormalizedEmailStoresOnlyHashAndRevokesOnlyCurrentToken() throws Exception {
        User user = account(true);
        var login = login(user.getEmail().toUpperCase(java.util.Locale.ROOT), PASSWORD);
        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(login.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
        assertThat(login.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat((String) JsonPath.read(login.body(), "$.tokenType")).isEqualTo("Bearer");
        assertThat((Number) JsonPath.read(login.body(), "$.expiresIn")).isEqualTo(1800);
        String first = token(login);
        String second = token(login(user.getEmail(), PASSWORD));
        assertThat(first).hasSize(43).isNotEqualTo(second);
        assertThat(tokens.findById(first)).isEmpty();
        assertThat(tokens.findById(TokenService.digest(first))).isPresent();
        var me = send("GET", "/auth/me", null, "Bearer " + first);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(me.body(), "$.email")).isEqualTo(user.getEmail());
        assertThat(send("GET", "/users", null, "Bearer " + first).statusCode()).isEqualTo(403);
        assertThat(send("POST", "/auth/logout", null, "Bearer " + first).statusCode()).isEqualTo(204);
        assertThat(send("GET", "/auth/me", null, "Bearer " + first).statusCode()).isEqualTo(401);
        assertThat(send("GET", "/auth/me", null, "Bearer " + second).statusCode()).isEqualTo(200);
    }

    @Test
    void rejectsExpiredTokensPasswordChangesInactiveAndDeletedAccounts() throws Exception {
        User user = account(true);
        String token = token(login(user.getEmail(), PASSWORD));
        var stored = tokens.findById(TokenService.digest(token)).orElseThrow();
        stored.setExpiresAt(Instant.now().minusSeconds(1));
        tokens.save(stored);
        assertThat(send("GET", "/auth/me", null, "Bearer " + token).statusCode()).isEqualTo(401);

        token = token(login(user.getEmail(), PASSWORD));
        user.setPasswordHash(encoder.encode("changed-password-123"));
        users.save(user);
        assertThat(send("GET", "/auth/me", null, "Bearer " + token).statusCode()).isEqualTo(401);

        token = token(login(user.getEmail(), "changed-password-123"));
        user.setActive(false);
        users.save(user);
        assertThat(send("GET", "/auth/me", null, "Bearer " + token).statusCode()).isEqualTo(401);
        user.setActive(true);
        users.save(user);
        users.deleteById(user.getId());
        assertThat(send("GET", "/auth/me", null, "Bearer " + token).statusCode()).isEqualTo(401);
    }

    @Test
    void returnsSameErrorForUnknownWrongPasswordAndDisabledAccountAndValidatesInput() throws Exception {
        User user = account(true);
        var wrong = login(user.getEmail(), "wrong-password");
        var unknown = login("missing-" + UUID.randomUUID() + "@example.com", PASSWORD);
        var disabled = login(account(false).getEmail(), PASSWORD);
        assertThat(wrong.statusCode()).isEqualTo(401);
        assertThat(unknown.statusCode()).isEqualTo(401);
        assertThat(disabled.statusCode()).isEqualTo(401);
        assertThat(wrong.body()).isEqualTo(unknown.body()).isEqualTo(disabled.body());
        assertThat(wrong.body()).doesNotContain(PASSWORD, user.getEmail());
        assertThat(login("invalid-email", PASSWORD).statusCode()).isEqualTo(400);
        assertThat(login(user.getEmail(), "").statusCode()).isEqualTo(400);
        assertThat(send("POST", "/auth/login", "{}", null).statusCode()).isEqualTo(400);
        assertThat(login(user.getEmail(), "a".repeat(1025)).statusCode()).isEqualTo(400);
    }

    @Test
    void throttlesEvenWhenAttemptsUseDifferentLetterCase() throws Exception {
        User user = account(true);
        for (int i = 0; i < 5; i++) {
            String email = i % 2 == 0 ? user.getEmail() : user.getEmail().toUpperCase(java.util.Locale.ROOT);
            assertThat(login(email, "wrong").statusCode()).isEqualTo(401);
        }
        var limited = login(user.getEmail(), PASSWORD);
        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(Long.parseLong(limited.headers().firstValue("Retry-After").orElseThrow())).isPositive();
    }

    @Test
    void rejectsMissingMalformedForgedTokensAndBasicAndDoesNotAcceptTokensInQueryString() throws Exception {
        User user = account(true);
        String token = token(login(user.getEmail(), PASSWORD));
        for (String authorization : new String[]{"Bearer bad", "Bearer " + "a".repeat(43), "Bearer ",
                "Basic " + Base64.getEncoder().encodeToString((user.getEmail() + ":" + PASSWORD).getBytes())}) {
            assertThat(send("GET", "/auth/me", null, authorization).statusCode()).isEqualTo(401);
        }
        assertThat(send("GET", "/auth/me", null, null).statusCode()).isEqualTo(401);
        assertThat(send("GET", "/auth/me?access_token=" + token, null, null).statusCode()).isEqualTo(401);
        assertThat(send("POST", "/auth/logout", null, null).statusCode()).isEqualTo(401);
        assertThat(send("GET", "/laboratory-analyses", null, null).statusCode()).isEqualTo(200);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void doesNotLogPasswordsOrIssuedTokensIncludingValidationFailures(CapturedOutput output) throws Exception {
        User user = account(true);
        String secret = "sensitive-login-value-".repeat(60);
        assertThat(login(user.getEmail(), secret).statusCode()).isEqualTo(400);
        assertThat(login("invalid-email", secret).statusCode()).isEqualTo(400);
        String issued = token(login(user.getEmail(), PASSWORD));
        assertThat(output.getAll()).doesNotContain(secret, issued);
    }

    private User account(boolean active) {
        var user = new User();
        user.setEmail("login-" + UUID.randomUUID() + "@example.com");
        user.setPasswordHash(encoder.encode(PASSWORD));
        user.setActive(active);
        return users.save(user);
    }

    private HttpResponse<String> login(String email, String password) throws Exception {
        return send("POST", "/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}", null);
    }

    private String token(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(200);
        return JsonPath.read(response.body(), "$.accessToken");
    }

    private HttpResponse<String> send(String method, String path, String body, String authorization) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path));
        if (authorization != null) request.header("Authorization", authorization);
        if (body != null) request.header("Content-Type", "application/json");
        return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
}
