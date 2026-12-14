package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.bootstrap.lab-admin.enabled=true",
        "app.bootstrap.lab-admin.email=lab-startup@example.com",
        "app.bootstrap.lab-admin.password=laboratory-startup-password"
})
class LaboratoryAdminStartupTests {
    @LocalServerPort int port;

    @Test
    void startupAccountLogsInAsAdminAndCannotAccessSuperadminStatistics() throws Exception {
        var client = HttpClient.newHttpClient();
        String origin = "http://localhost:" + port + "/api/v1";
        var login = client.send(HttpRequest.newBuilder(URI.create(origin + "/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"lab-startup@example.com\",\"password\":\"laboratory-startup-password\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).isEqualTo(200);
        String token = JsonPath.read(login.body(), "$.accessToken");
        var me = client.send(HttpRequest.newBuilder(URI.create(origin + "/auth/me"))
                .header("Authorization", "Bearer " + token).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<java.util.List<String>>read(me.body(), "$.roles")).containsExactly("ADMIN");
        var forbidden = client.send(HttpRequest.newBuilder(URI.create(origin + "/statistics/dashboard"))
                .header("Authorization", "Bearer " + token).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(forbidden.statusCode()).isEqualTo(403);
    }
}
