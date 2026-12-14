package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.jayway.jsonpath.JsonPath;
import com.adarksolutions.acapulco_indications.entity.AnalysisView;
import com.adarksolutions.acapulco_indications.entity.AnalysisType;
import com.adarksolutions.acapulco_indications.entity.LaboratoryAnalysis;
import com.adarksolutions.acapulco_indications.entity.PublicationStatus;
import com.adarksolutions.acapulco_indications.entity.User;
import com.adarksolutions.acapulco_indications.entity.UserRole;
import com.adarksolutions.acapulco_indications.repository.AnalysisViewRepository;
import com.adarksolutions.acapulco_indications.repository.AnalysisTypeRepository;
import com.adarksolutions.acapulco_indications.repository.LaboratoryAnalysisRepository;
import com.adarksolutions.acapulco_indications.repository.RoleRepository;
import com.adarksolutions.acapulco_indications.repository.UserRepository;
import com.adarksolutions.acapulco_indications.repository.UserRoleRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.auth.basic-enabled=false")
@Import(DashboardStatisticsIntegrationTests.TimeConfig.class)
class DashboardStatisticsIntegrationTests {
    @LocalServerPort int port;
    @Autowired LaboratoryAnalysisRepository analyses;
    @Autowired UserRepository users;
    @Autowired AnalysisViewRepository views;
    @Autowired AnalysisTypeRepository categories;
    @Autowired RoleRepository roles;
    @Autowired UserRoleRepository assignments;
    @Autowired PasswordEncoder encoder;
    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void countsAllTestsActiveAccountsAndThirtyCalendarDaysInLima() throws Exception {
        String token = login("api-test@example.com", "test-admin-password");
        var before = get("GET", token);
        assertThat(before.statusCode()).isEqualTo(200);
        assertThat(before.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
        var draft = analysis(PublicationStatus.DRAFT);
        var published = analysis(PublicationStatus.PUBLISHED);
        User active = account(true);
        account(false);
        // At 02:00 UTC on Nov 30, it is still Nov 29 in Lima.
        // The inclusive 30-day window is Oct 31 through Nov 29 (05:00 UTC boundaries).
        view(published, "2026-10-31T04:59:59Z");
        view(published, "2026-10-31T05:00:00Z");
        view(published, "2026-11-30T04:59:59Z");
        view(published, "2026-11-30T05:00:00Z");
        var after = get("GET", token);
        assertThat(count(after, "totalTests")).isEqualTo(count(before, "totalTests") + 2);
        assertThat(count(after, "publishedTests")).isEqualTo(count(before, "publishedTests") + 1);
        assertThat(count(after, "draftTests")).isEqualTo(count(before, "draftTests") + 1);
        assertThat(count(after, "activeUsers")).isEqualTo(count(before, "activeUsers") + 1);
        assertThat(count(after, "visitsLast30Days")).isEqualTo(count(before, "visitsLast30Days") + 2);

        draft.setStatus(PublicationStatus.PUBLISHED);
        analyses.save(draft);
        active.setActive(false);
        users.save(active);
        var updated = get("GET", token);
        assertThat(count(updated, "publishedTests")).isEqualTo(count(after, "publishedTests") + 1);
        assertThat(count(updated, "draftTests")).isEqualTo(count(after, "draftTests") - 1);
        assertThat(count(updated, "activeUsers")).isEqualTo(count(after, "activeUsers") - 1);
        assertThat(updated.body()).doesNotContain("email", "password", "visitorId", "accessToken");
    }

    @Test
    void groupsAllTestsByCategoryIncludingDraftsAndUncategorized() throws Exception {
        var category = new AnalysisType();
        category.setName("Categoría " + UUID.randomUUID());
        category = categories.save(category);
        var draft = analysis(PublicationStatus.DRAFT);
        draft.setAnalysisType(category);
        analyses.save(draft);
        var published = analysis(PublicationStatus.PUBLISHED);
        published.setAnalysisType(category);
        analyses.save(published);
        analysis(PublicationStatus.DRAFT);
        var response = get("GET", login("api-test@example.com", "test-admin-password"));
        var counts = JsonPath.<java.util.List<Number>>read(response.body(), "$.testsByCategory[?(@.categoryId == " + category.getId() + ")].totalTests");
        assertThat(counts).hasSize(1);
        assertThat(counts.getFirst().longValue()).isEqualTo(2);
        var names = JsonPath.<java.util.List<String>>read(response.body(), "$.testsByCategory[?(@.categoryId == null)].name");
        assertThat(names).containsExactly("Sin categoría");
        long total = JsonPath.<java.util.List<Number>>read(response.body(), "$.testsByCategory[*].totalTests")
                .stream().mapToLong(Number::longValue).sum();
        assertThat(total).isEqualTo(count(response, "totalTests"));
    }

    @Test
    void returnsEightMostViewedTestsInOrderIncludingDeletedTestNames() throws Exception {
        for (int i = 0; i < 10; i++) {
            for (int visit = 0; visit < 10 - i; visit++) {
                views.save(new AnalysisView(new UUID(0, 9_000_000L + i), "Prueba histórica " + i,
                        UUID.randomUUID(), Instant.parse("2026-11-29T12:00:00Z")));
            }
        }
        var response = get("GET", login("api-test@example.com", "test-admin-password"));
        var ids = JsonPath.<java.util.List<String>>read(response.body(), "$.mostViewed[*].analysisId");
        assertThat(ids).containsExactlyElementsOf(java.util.stream.LongStream.range(9_000_000L, 9_000_008L)
                .mapToObj(id -> new UUID(0, id).toString()).toList());
        assertThat((String) JsonPath.read(response.body(), "$.mostViewed[0].name")).isEqualTo("Prueba histórica 0");
        assertThat(((Number) JsonPath.read(response.body(), "$.mostViewed[0].visits")).longValue()).isEqualTo(10);
    }

    @Test
    void rejectsAnonymousAndLaboratoryAdminsForGetAndHead() throws Exception {
        User admin = account(true);
        var assignment = new UserRole();
        assignment.setUser(admin);
        assignment.setRole(roles.findByName("ADMIN").orElseThrow());
        assignments.save(assignment);
        String token = login(admin.getEmail(), "dashboard-test-password");
        for (String method : new String[] {"GET", "HEAD"}) {
            assertThat(get(method, null).statusCode()).isEqualTo(401);
            assertThat(get(method, token).statusCode()).isEqualTo(403);
            assertThat(get(method, login("api-test@example.com", "test-admin-password")).statusCode()).isEqualTo(200);
        }
    }

    private LaboratoryAnalysis analysis(PublicationStatus status) {
        var analysis = new LaboratoryAnalysis();
        analysis.setName("Prueba del dashboard");
        analysis.setStatus(status);
        return analyses.save(analysis);
    }

    private User account(boolean active) {
        var user = new User();
        user.setEmail(UUID.randomUUID() + "@example.com");
        user.setPasswordHash(encoder.encode("dashboard-test-password"));
        user.setActive(active);
        return users.save(user);
    }

    private void view(LaboratoryAnalysis analysis, String timestamp) {
        views.save(new AnalysisView(analysis.getId(), analysis.getName(), UUID.randomUUID(), Instant.parse(timestamp)));
    }

    private long count(HttpResponse<String> response, String field) {
        return ((Number) JsonPath.read(response.body(), "$." + field)).longValue();
    }

    private HttpResponse<String> get(String method, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/statistics/dashboard"))
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (token != null) request.header("Authorization", "Bearer " + token);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String login(String email, String password) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return JsonPath.read(response.body(), "$.accessToken");
    }

    @TestConfiguration
    static class TimeConfig {
        @Bean @Primary
        Clock dashboardClock() {
            return Clock.fixed(Instant.parse("2026-11-30T02:00:00Z"), ZoneOffset.UTC);
        }
    }
}
