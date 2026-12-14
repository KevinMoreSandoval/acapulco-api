package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import com.adarksolutions.acapulco_indications.repository.UserRepository;

@ActiveProfiles("prod")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:production-profile;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "BOOTSTRAP_ADMIN_ENABLED=false", "BOOTSTRAP_LAB_ADMIN_ENABLED=true", "AUTH_BASIC_ENABLED=true",
        "DB_DDL_AUTO=create-drop", "PORT=0" })
class ProductionProfileIntegrationTests {
    @LocalServerPort int port;
    @Autowired Environment environment;
    @Autowired UserRepository users;
    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void productionStartsWithMigrationsWithoutTestAccountsOrDevelopmentAuthentication() throws Exception {
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
        assertThat(environment.getProperty("app.auth.basic-enabled", Boolean.class)).isFalse();
        assertThat(environment.getProperty("app.bootstrap.lab-admin.enabled", Boolean.class)).isFalse();
        assertThat(environment.getProperty("spring.flyway.baseline-on-migrate", Boolean.class)).isFalse();
        assertThat(users.count()).isZero();
        assertThat(get("/api/v1/analysis-types").statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void productionDoesNotExposeSwaggerOrOpenApi() throws Exception {
        assertThat(get("/v3/api-docs").statusCode()).isEqualTo(404);
        assertThat(get("/swagger-ui/index.html").statusCode()).isEqualTo(404);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
