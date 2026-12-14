package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import com.adarksolutions.acapulco_indications.repository.RoleRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(ViewStatisticsIntegrationTests.TimeConfig.class)
class ViewStatisticsIntegrationTests {
    private static final String ADMIN_EMAIL = "api-test@example.com";
    private static final String ADMIN_PASSWORD = "test-admin-password";
    @LocalServerPort
    int port;
    @Autowired
    MutableClock clock;
    @Autowired
    RoleRepository roles;

    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void resetTime() {
        clock.set(Instant.parse("2026-11-29T17:00:00Z"));
    }

    @Test
    void recordsOnlyPublishedAnalysesAndDoesNotCountNormalGets() throws Exception {
        String analysisId = createAnalysis(false);
        assertThat(view(analysisId, UUID.randomUUID()).statusCode()).isEqualTo(404);
        assertThat(view(UUID.randomUUID().toString(), UUID.randomUUID()).statusCode()).isEqualTo(404);
        publish(analysisId);
        assertThat(anonymous("GET", "/laboratory-analyses/" + analysisId, null).statusCode()).isEqualTo(200);
        assertThat(anonymous("GET", "/laboratory-analyses/" + analysisId + "/indications", null).statusCode()).isEqualTo(200);
        assertThat(visits(analysisId)).isZero();
        assertThat(view(analysisId, UUID.randomUUID()).statusCode()).isEqualTo(204);
        assertThat(visits(analysisId)).isEqualTo(1);
    }

    @Test
    void deduplicatesForThirtyMinutesWithoutExtendingTheWindowOnEveryReload() throws Exception {
        String analysisId = createAnalysis(true);
        UUID visitor = UUID.randomUUID();
        assertThat(view(analysisId, visitor).statusCode()).isEqualTo(204);
        clock.set(Instant.parse("2026-11-29T17:29:59Z"));
        assertThat(view(analysisId, visitor).statusCode()).isEqualTo(204);
        assertThat(visits(analysisId)).isEqualTo(1);
        clock.set(Instant.parse("2026-11-29T17:30:00Z"));
        assertThat(view(analysisId, visitor).statusCode()).isEqualTo(204);
        var stats = stats(analysisId);
        assertThat(number(stats, "$.visits")).isEqualTo(2);
        assertThat(number(stats, "$.uniqueVisitors")).isEqualTo(1);
    }

    @Test
    void concurrentRequestsFromTheSameBrowserCreateOnlyOneVisit() throws Exception {
        String analysisId = createAnalysis(true);
        UUID visitor = UUID.randomUUID();
        var requests = new java.util.ArrayList<java.util.concurrent.CompletableFuture<HttpResponse<String>>>();
        for (int i = 0; i < 12; i++) {
            requests.add(client.sendAsync(HttpRequest.newBuilder(uri("/laboratory-analyses/" + analysisId + "/views"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"visitorId\":\"" + visitor + "\"}")).build(),
                    HttpResponse.BodyHandlers.ofString()));
        }
        java.util.concurrent.CompletableFuture.allOf(
                requests.toArray(java.util.concurrent.CompletableFuture[]::new))
                .get(30, java.util.concurrent.TimeUnit.SECONDS);
        for (var response : requests) {
            assertThat(response.join().statusCode()).isEqualTo(204);
        }
        assertThat(visits(analysisId)).isEqualTo(1);
    }

    @Test
    void countsDistinctVisitorsAcrossAnalysesAndRanksByVisits() throws Exception {
        clock.set(Instant.parse("2026-11-27T17:00:00Z"));
        String first = createAnalysis(true);
        String second = createAnalysis(true);
        UUID sameBrowser = UUID.randomUUID();
        assertThat(view(first, sameBrowser).statusCode()).isEqualTo(204);
        assertThat(view(second, sameBrowser).statusCode()).isEqualTo(204);
        assertThat(view(first, UUID.randomUUID()).statusCode()).isEqualTo(204);
        var stats = admin("GET", "/statistics/views?from=2026-11-27&to=2026-11-27", null);
        assertThat(stats.statusCode()).isEqualTo(200);
        assertThat(number(stats, "$.visits")).isEqualTo(3);
        assertThat(number(stats, "$.uniqueVisitors")).isEqualTo(2);
        assertThat((String) JsonPath.read(stats.body(), "$.mostViewed[0].analysisId")).isEqualTo(first);
        assertThat(number(stats, "$.mostViewed[0].visits")).isEqualTo(2);
        assertThat(number(stats, "$.mostViewed[0].uniqueVisitors")).isEqualTo(2);
        assertThat(stats.body()).doesNotContain(sameBrowser.toString(), "visitorId");
        var publicRanking = anonymous("GET", "/statistics/views/public-ranking", null);
        assertThat(publicRanking.statusCode()).isEqualTo(200);
        var firstPublicAnalysis = JsonPath.<java.util.List<java.util.Map<String, Object>>>read(
                publicRanking.body(), "$").stream()
                .filter(row -> first.equals(row.get("analysisId")))
                .findFirst().orElseThrow();
        assertThat(((Number) firstPublicAnalysis.get("visits")).longValue()).isEqualTo(2);
        assertThat(publicRanking.body()).doesNotContain("uniqueVisitors", "visitorId", "name");
    }

    @Test
    void dateRangesIncludeTheWholeDayInLimaAndExcludeTheFollowingDay() throws Exception {
        String analysisId = createAnalysis(true);
        for (String timestamp : new String[] {"2026-11-29T04:59:59Z", "2026-11-29T05:00:00Z",
                "2026-11-30T04:59:59Z", "2026-11-30T05:00:00Z"}) {
            clock.set(Instant.parse(timestamp));
            assertThat(view(analysisId, UUID.randomUUID()).statusCode()).isEqualTo(204);
        }
        var stats = admin("GET", "/statistics/views?analysisId=" + analysisId
                + "&from=2026-11-29&to=2026-11-29", null);
        assertThat(stats.statusCode()).isEqualTo(200);
        assertThat(number(stats, "$.visits")).isEqualTo(2);
        assertThat((String) JsonPath.read(stats.body(), "$.timezone")).isEqualTo("America/Lima");
        assertThat((String) JsonPath.read(stats.body(), "$.from")).isEqualTo("2026-11-29");
        assertThat((String) JsonPath.read(stats.body(), "$.to")).isEqualTo("2026-11-29");
    }

    @Test
    void statisticsAreSuperAdminOnlyAndViewsDoNotCreateAuditEntries() throws Exception {
        String analysisId = createAnalysis(true);
        String email = UUID.randomUUID() + "@example.com";
        String password = "example-password-1234";
        String userId = id(created(admin("POST", "/users",
                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"active\":true}")));
        String roleId = roles.findByName("ADMIN").orElseThrow().getId().toString();
        assertThat(admin("PUT", "/users/" + userId + "/roles/" + roleId, null).statusCode()).isEqualTo(204);
        assertThat(anonymous("GET", "/statistics/views", null).statusCode()).isEqualTo(401);
        assertThat(anonymous("GET", "/statistics/views/public-ranking", null).statusCode()).isEqualTo(200);
        assertThat(send("GET", "/statistics/views", null, email, password).statusCode()).isEqualTo(403);
        assertThat(admin("GET", "/statistics/views", null).statusCode()).isEqualTo(200);
        var before = admin("GET", "/audit-logs?analysisId=" + analysisId, null);
        long beforeCount = number(before, "$.totalElements");
        assertThat(view(analysisId, UUID.randomUUID()).statusCode()).isEqualTo(204);
        assertThat(number(admin("GET", "/audit-logs?analysisId=" + analysisId, null), "$.totalElements"))
                .isEqualTo(beforeCount);
    }

    @Test
    void validatesVisitorsDatesAndLimits() throws Exception {
        String analysisId = createAnalysis(true);
        String path = "/laboratory-analyses/" + analysisId + "/views";
        assertThat(anonymous("POST", path, "{}").statusCode()).isEqualTo(400);
        assertThat(anonymous("POST", path, "{\"visitorId\":null}").statusCode()).isEqualTo(400);
        assertThat(anonymous("POST", path, "{\"visitorId\":\"invalid\"}").statusCode()).isEqualTo(400);
        assertThat(admin("GET", "/statistics/views?from=2026-11-30&to=2026-11-29", null).statusCode()).isEqualTo(400);
        assertThat(admin("GET", "/statistics/views?from=2020-01-01&to=2026-11-29", null).statusCode()).isEqualTo(400);
        assertThat(admin("GET", "/statistics/views?limit=101", null).statusCode()).isEqualTo(400);
        assertThat(admin("GET", "/statistics/views?from=invalid", null).statusCode()).isEqualTo(400);
        assertThat(admin("GET", "/statistics/views?analysisId=-1", null).statusCode()).isEqualTo(400);
        assertThat(visits(analysisId)).isZero();
    }

    @Test
    void retainsStatisticsWhenAnAnalysisIsDeleted() throws Exception {
        String analysisId = createAnalysis(true);
        assertThat(view(analysisId, UUID.randomUUID()).statusCode()).isEqualTo(204);
        for (String resource : new String[] {"conditions", "indications", "interpretations"}) {
            String path = "/laboratory-analyses/" + analysisId + "/" + resource;
            var details = admin("GET", path, null);
            for (Number detailId : JsonPath.<java.util.List<Number>>read(details.body(), "$.content[*].id")) {
                assertThat(admin("DELETE", path + "/" + detailId, null).statusCode()).isEqualTo(204);
            }
        }
        assertThat(admin("DELETE", "/laboratory-analyses/" + analysisId, null).statusCode()).isEqualTo(204);
        var history = stats(analysisId);
        assertThat(history.statusCode()).isEqualTo(200);
        assertThat(number(history, "$.visits")).isEqualTo(1);
        assertThat((String) JsonPath.read(history.body(), "$.mostViewed[0].name")).isEqualTo("Prueba de visitas");
    }

    private String createAnalysis(boolean published) throws Exception {
        String typeId = id(created(admin("POST", "/analysis-types", "{\"name\":\"Área estadística\"}")));
        String analysisId = id(created(admin("POST", "/laboratory-analyses",
                "{\"name\":\"Prueba de visitas\",\"analysisTypeId\":" + typeId + "}")));
        if (published) publish(analysisId);
        return analysisId;
    }

    private void publish(String analysisId) throws Exception {
        for (String resource : new String[] {"conditions", "indications", "interpretations"}) {
            String field = resource.substring(0, resource.length() - 1);
            created(admin("POST", "/laboratory-analyses/" + analysisId + "/" + resource,
                    "{\"" + field + "\":\"Contenido para publicar\",\"displayOrder\":0}"));
        }
        assertThat(admin("PUT", "/laboratory-analyses/" + analysisId + "/publication",
                "{\"status\":\"PUBLISHED\"}").statusCode()).isEqualTo(200);
    }

    private HttpResponse<String> view(String analysisId, UUID visitorId) throws Exception {
        return anonymous("POST", "/laboratory-analyses/" + analysisId + "/views",
                "{\"visitorId\":\"" + visitorId + "\"}");
    }

    private HttpResponse<String> stats(String analysisId) throws Exception {
        return admin("GET", "/statistics/views?analysisId=" + analysisId + "&from=2026-11-29&to=2026-11-29", null);
    }

    private long visits(String analysisId) throws Exception {
        var response = stats(analysisId);
        assertThat(response.statusCode()).isEqualTo(200);
        return number(response, "$.visits");
    }

    private long number(HttpResponse<String> response, String path) {
        return ((Number) JsonPath.read(response.body(), path)).longValue();
    }

    private String id(HttpResponse<String> response) {
        return JsonPath.read(response.body(), "$.id").toString();
    }

    private HttpResponse<String> created(HttpResponse<String> response) {
        assertThat(response.statusCode()).withFailMessage(response.body()).isEqualTo(201);
        return response;
    }

    private HttpResponse<String> admin(String method, String path, String body) throws Exception {
        return send(method, path, body, ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    private HttpResponse<String> anonymous(String method, String path, String body) throws Exception {
        return send(method, path, body, null, null);
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + "/api/v1" + path);
    }

    private HttpResponse<String> send(String method, String path, String body, String email, String password)
            throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
                .timeout(java.time.Duration.ofSeconds(30));
        if (email != null) builder.header("Authorization", "Basic " + Base64.getEncoder().encodeToString(
                (email + ":" + password).getBytes(StandardCharsets.UTF_8)));
        return client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    @TestConfiguration
    static class TimeConfig {
        @Bean
        @Primary
        MutableClock testStatisticsClock() {
            return new MutableClock(new AtomicReference<>(Instant.parse("2026-11-29T17:00:00Z")), ZoneOffset.UTC);
        }
    }

    static class MutableClock extends Clock {
        private final AtomicReference<Instant> now;
        private final ZoneId zone;

        MutableClock(AtomicReference<Instant> now, ZoneId zone) {
            this.now = now;
            this.zone = zone;
        }

        void set(Instant instant) { now.set(instant); }
        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId zone) { return new MutableClock(now, zone); }
        @Override public Instant instant() { return now.get(); }
    }
}
