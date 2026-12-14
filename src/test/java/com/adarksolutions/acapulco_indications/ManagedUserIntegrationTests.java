package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import com.adarksolutions.acapulco_indications.repository.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"app.auth.basic-enabled=false", "app.invitation.public-url=http://localhost:3000"})
class ManagedUserIntegrationTests {
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.adarksolutions.acapulco_indications.service.InvitationMailer invitationMailer;
    @LocalServerPort int port;
    @Autowired UserRepository users;
    @Autowired UserProfileRepository profiles;
    @Autowired UserRoleRepository assignments;
    @Autowired RoleRepository roles;
    private final HttpClient client = HttpClient.newHttpClient();
    private static final String PASSWORD = "users-test-password-123";

    @Test
    void createsFiltersUpdatesWithoutPasswordAndDeletesRelatedDataAtomically() throws Exception {
        String admin = login("api-test@example.com", "test-admin-password");
        String email = "managed-" + UUID.randomUUID() + "@example.com";
        UUID role = roles.findByName("ADMIN").orElseThrow().getId();
        var created = send("POST", "/user-management", body(email, "Ana%_!", "Vargas", PASSWORD, true, role), admin);
        assertThat(created.statusCode()).withFailMessage(created.body()).isEqualTo(201);
        String id = JsonPath.read(created.body(), "$.id");
        UUID userId = UUID.fromString(id);
        assertThat((String) JsonPath.read(created.body(), "$.firstName")).isEqualTo("Ana%_!");
        assertThat(created.body()).doesNotContain(PASSWORD, "passwordHash");
        String hash = users.findById(userId).orElseThrow().getPasswordHash();
        String token = login(email, PASSWORD);
        var list = send("GET", "/user-management?search=Ana%25_%21&roleId=" + role + "&active=true&size=1", null, admin);
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat(((Number) JsonPath.read(list.body(), "$.totalElements")).longValue()).isEqualTo(1);
        assertThat((String) JsonPath.read(list.body(), "$.content[0].id")).isEqualTo(id);
        assertThat(list.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");

        var updated = send("PUT", "/user-management/" + id, body(email, "Ana María", "Vargas", null, true, role), admin);
        assertThat(updated.statusCode()).withFailMessage(updated.body()).isEqualTo(200);
        assertThat(users.findById(userId).orElseThrow().getPasswordHash()).isEqualTo(hash);
        assertThat(send("GET", "/auth/me", null, token).statusCode()).isEqualTo(200);
        assertThat(profiles.findById(userId).orElseThrow().getFirstName()).isEqualTo("Ana María");
        String newPassword = "new-users-password-123";
        assertThat(send("PUT", "/user-management/" + id, body(email, "Ana", "Vargas", newPassword, false, role), admin).statusCode()).isEqualTo(200);
        assertThat(send("GET", "/auth/me", null, token).statusCode()).isEqualTo(401);
        assertThat(send("DELETE", "/user-management/" + id, null, admin).statusCode()).isEqualTo(204);
        assertThat(users.existsById(userId)).isFalse();
        assertThat(profiles.existsById(userId)).isFalse();
        assertThat(assignments.existsByUser_Id(userId)).isFalse();
    }

    @Test
    void rejectsInvalidRolesAndDuplicateEmailsWithoutPartialAccounts() throws Exception {
        String token = login("api-test@example.com", "test-admin-password");
        String email = "rollback-" + UUID.randomUUID() + "@example.com";
        assertThat(send("POST", "/user-management", body(email, "Test", "User", PASSWORD, true, UUID.randomUUID()), token).statusCode()).isEqualTo(400);
        assertThat(users.findByEmailIgnoreCase(email)).isEmpty();
        UUID role = roles.findByName("ADMIN").orElseThrow().getId();
        assertThat(send("POST", "/user-management", body(email, "Test", "User", "short", true, role), token).statusCode()).isEqualTo(400);
        assertThat(users.findByEmailIgnoreCase(email)).isEmpty();
        assertThat(send("POST", "/user-management", body(email, "Test", "User", PASSWORD, true, role), token).statusCode()).isEqualTo(201);
        assertThat(send("POST", "/user-management", body(email, "Other", "Name", PASSWORD, true, role), token).statusCode()).isEqualTo(409);
        assertThat(profiles.findById(users.findByEmailIgnoreCase(email).orElseThrow().getId()).orElseThrow().getFirstName()).isEqualTo("Test");
    }

    @Test
    void createsActiveAccountsWithoutManualCredentialsAndPreservesExistingStateOnEdit() throws Exception {
        String token = login("api-test@example.com", "test-admin-password");
        String email = "automatic-" + UUID.randomUUID() + "@example.com";
        UUID role = roles.findByName("ADMIN").orElseThrow().getId();
        String minimal = "{\"firstName\":\"Nuevo\",\"lastName\":\"Usuario\",\"email\":\"" + email + "\",\"roleIds\":[\"" + role + "\"]}";
        var created = send("POST", "/user-management", minimal, token);
        assertThat(created.statusCode()).withFailMessage(created.body()).isEqualTo(201);
        assertThat((Boolean) JsonPath.read(created.body(), "$.active")).isTrue();
        assertThat(created.body()).doesNotContain("password", "credential");
        String id = JsonPath.read(created.body(), "$.id");
        UUID uuid = UUID.fromString(id);
        String hash = users.findById(uuid).orElseThrow().getPasswordHash();
        assertThat(hash).isNotBlank();
        assertThat(send("PUT", "/user-management/" + id, minimal, token).statusCode()).isEqualTo(200);
        assertThat(users.findById(uuid).orElseThrow().getPasswordHash()).isEqualTo(hash);
        assertThat(send("PUT", "/user-management/" + id, body(email, "Nuevo", "Usuario", null, false, role), token).statusCode()).isEqualTo(200);
        assertThat(send("PUT", "/user-management/" + id, minimal, token).statusCode()).isEqualTo(200);
        assertThat(users.findById(uuid).orElseThrow().isActive()).isFalse();
        assertThat(users.findById(uuid).orElseThrow().getPasswordHash()).isEqualTo(hash);
        String secondEmail = "always-active-" + UUID.randomUUID() + "@example.com";
        var forcedActive = send("POST", "/user-management", body(secondEmail, "Nuevo", "Usuario", null, false, role), token);
        assertThat(forcedActive.statusCode()).isEqualTo(201);
        assertThat((Boolean) JsonPath.read(forcedActive.body(), "$.active")).isTrue();
    }

    @Test
    void enforcesSuperadminAccessAndProtectsOwnAccount() throws Exception {
        String token = login("api-test@example.com", "test-admin-password");
        var self = users.findByEmailIgnoreCase("api-test@example.com").orElseThrow();
        UUID adminRole = roles.findByName("ADMIN").orElseThrow().getId();
        assertThat(send("DELETE", "/user-management/" + self.getId(), null, token).statusCode()).isEqualTo(409);
        assertThat(send("PUT", "/user-management/" + self.getId(), body(self.getEmail(), "Self", "User", null, true, adminRole), token).statusCode()).isEqualTo(409);
        String email = "staff-" + UUID.randomUUID() + "@example.com";
        assertThat(send("POST", "/user-management", body(email, "Staff", "User", PASSWORD, true, adminRole), token).statusCode()).isEqualTo(201);
        String staff = login(email, PASSWORD);
        for (String method : List.of("GET", "HEAD", "POST", "PUT", "DELETE")) {
            String path = "/user-management" + (List.of("PUT", "DELETE").contains(method) ? "/" + self.getId() : "");
            String payload = List.of("PUT", "POST").contains(method) ? body(email, "Staff", "User", PASSWORD, true, adminRole) : null;
            assertThat(send(method, path, payload, staff).statusCode()).isEqualTo(403);
            assertThat(send(method, path, payload, null).statusCode()).isEqualTo(401);
        }
    }

    private String body(String email, String firstName, String lastName, String password, boolean active, UUID role) {
        return "{\"email\":\"" + email + "\",\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName
                + "\",\"password\":" + (password == null ? "null" : "\"" + password + "\"") + ",\"active\":" + active + ",\"roleIds\":[\"" + role + "\"]}";
    }
    private String login(String email, String password) throws Exception {
        var response = send("POST", "/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}", null);
        assertThat(response.statusCode()).isEqualTo(200);
        return JsonPath.read(response.body(), "$.accessToken");
    }
    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) request.header("Content-Type", "application/json");
        if (token != null) request.header("Authorization", "Bearer " + token);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
