package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import com.adarksolutions.acapulco_indications.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.bootstrap.admin.email=api-test@example.com", "app.bootstrap.admin.password=test-admin-password"})
class ApiIntegrationTests {
    @LocalServerPort
    int port;
    @Autowired
    UserRepository users;
    @Autowired
    PasswordEncoder passwordEncoder;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void exposesSwaggerAndDocumentsPublicAndProtectedOperations() throws Exception {
        var ui = client.send(HttpRequest.newBuilder(URI.create(
                "http://localhost:" + port + "/swagger-ui/index.html")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(ui.statusCode()).isEqualTo(200);
        assertThat(ui.body()).contains("swagger-ui");

        var docs = client.send(HttpRequest.newBuilder(URI.create(
                "http://localhost:" + port + "/v3/api-docs")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(docs.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(docs.body(), "$.components.securitySchemes.basicAuth.scheme"))
                .isEqualTo("basic");
        assertThat((java.util.List<?>) JsonPath.read(docs.body(),
                "$.paths['/api/v1/analysis-types'].get.security")).isEmpty();
        assertThat((java.util.List<?>) JsonPath.read(docs.body(), "$.security[0].basicAuth")).isEmpty();
        java.util.Map<?, ?> userCreation = JsonPath.read(docs.body(), "$.paths['/api/v1/users'].post");
        assertThat(userCreation.containsKey("security")).isFalse();
        assertThat((String) JsonPath.read(docs.body(),
                "$.paths['/api/v1/analysis-types'].post.requestBody.content['application/json'].schema['$ref']"))
                .endsWith("/AnalysisTypeRequest");
        assertThat(docs.body()).contains("AnalysisTypeResponse", "UserResponse");
        assertThat(docs.body()).doesNotContain("MedicalSpecialty", "LaboratoryAnalysisSpecialty",
                "/medical-specialties", "/specialties");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/analysis-types", "/sample-types", "/laboratory-analyses"})
    void allowsAnonymousCatalogReads(String path) throws Exception {
        assertThat(sendAnonymous("GET", path).statusCode()).isEqualTo(200);
        assertThat(sendAnonymous("HEAD", path).statusCode()).isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/users", "/roles", "/users/00000000-0000-0000-0000-000000000001",
            "/users/00000000-0000-0000-0000-000000000001/profile",
            "/users/00000000-0000-0000-0000-000000000001/roles"})
    void keepsAdministrativeReadsProtected(String path) throws Exception {
        assertThat(sendAnonymous("GET", path).statusCode()).isEqualTo(401);
        assertThat(sendAnonymous("HEAD", path).statusCode()).isEqualTo(401);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/analysis-types", "/sample-types", "/laboratory-analyses",
            "/laboratory-analyses/1/conditions", "/laboratory-analyses/1/indications",
            "/laboratory-analyses/1/interpretations",
            "/users", "/roles"})
    void rejectsAnonymousWrites(String path) throws Exception {
        assertThat(sendAnonymous("POST", path).statusCode()).isEqualTo(401);
        for (String method : new String[] {"PUT", "PATCH", "DELETE"}) {
            assertThat(sendAnonymous(method, path + "/1").statusCode()).isEqualTo(401);
        }
    }

    @Test
    void allowsAnonymousReadsOfAnalysisDetails() throws Exception {
        String typeId = create("/analysis-types", "{\"name\":\"Tipo público\"}");
        String analysisId = create("/laboratory-analyses",
                "{\"name\":\"Análisis público\",\"analysisTypeId\":" + typeId + "}");
        String path = "/laboratory-analyses/" + analysisId;
        var details = new java.util.LinkedHashMap<String, String>();
        for (String resource : new String[] {"conditions", "indications", "interpretations"}) {
            String field = resource.substring(0, resource.length() - 1);
            String detailId = create(path + "/" + resource,
                    "{\"" + field + "\":\"Texto público\",\"displayOrder\":0}");
            details.put(resource, detailId);
        }
        assertThat(send("PUT", path + "/publication", "{\"status\":\"PUBLISHED\"}").statusCode()).isEqualTo(200);
        assertThat(sendAnonymous("GET", "/analysis-types/" + typeId).statusCode()).isEqualTo(200);
        assertThat(sendAnonymous("GET", path).statusCode()).isEqualTo(200);
        assertThat(sendAnonymous("GET", path + "/instructions").statusCode()).isEqualTo(404);
        for (var entry : details.entrySet()) {
            String resource = entry.getKey();
            String field = resource.substring(0, resource.length() - 1);
            String detailId = entry.getValue();
            assertThat(sendAnonymous("GET", path + "/" + resource).statusCode()).isEqualTo(200);
            var detail = sendAnonymous("GET", path + "/" + resource + "/" + detailId);
            assertThat(detail.statusCode()).isEqualTo(200);
            assertThat((String) JsonPath.read(detail.body(), "$." + field)).isEqualTo("Texto público");
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6})
    void rejectsPublicationWhenAnyRequiredSectionIsMissing(int presentSections) throws Exception {
        String typeId = create("/analysis-types", "{\"name\":\"Regla de publicación\"}");
        String analysisId = create("/laboratory-analyses",
                "{\"name\":\"Prueba incompleta\",\"analysisTypeId\":" + typeId + "}");
        String path = "/laboratory-analyses/" + analysisId;
        String otherId = create("/laboratory-analyses",
                "{\"name\":\"Otra prueba\",\"analysisTypeId\":" + typeId + "}");
        String[] resources = {"conditions", "indications", "interpretations"};
        String[] names = {"condición", "indicación", "interpretación"};
        for (int index = 0; index < resources.length; index++) {
            String field = resources[index].substring(0, resources[index].length() - 1);
            String body = "{\"" + field + "\":\"Contenido\",\"displayOrder\":0}";
            // Content from another analysis must never satisfy this analysis's requirements.
            create("/laboratory-analyses/" + otherId + "/" + resources[index], body);
            if ((presentSections & (1 << index)) != 0) create(path + "/" + resources[index], body);
        }
        var rejected = send("PUT", path + "/publication", "{\"status\":\"PUBLISHED\"}");
        assertThat(rejected.statusCode()).isEqualTo(409);
        assertThat(rejected.headers().firstValue("Content-Type").orElse("")).contains("application/problem+json");
        String detail = JsonPath.read(rejected.body(), "$.detail");
        for (int index = 0; index < resources.length; index++) {
            if ((presentSections & (1 << index)) == 0) assertThat(detail).contains(names[index]);
        }
        assertThat((String) JsonPath.read(send("GET", path, null).body(), "$.status")).isEqualTo("DRAFT");
        assertThat(sendAnonymous("GET", path).statusCode()).isEqualTo(404);
        var audit = send("GET", "/audit-logs?analysisId=" + analysisId + "&action=PUBLISH", null);
        assertThat(((Number) JsonPath.read(audit.body(), "$.totalElements")).intValue()).isZero();
        assertThat(send("PUT", path + "/publication", "{\"status\":\"DRAFT\"}").statusCode()).isEqualTo(200);
        for (int index = 0; index < resources.length; index++) {
            if ((presentSections & (1 << index)) == 0) {
                String field = resources[index].substring(0, resources[index].length() - 1);
                create(path + "/" + resources[index], "{\"" + field + "\":\"Contenido faltante\",\"displayOrder\":0}");
            }
        }
        assertThat(send("PUT", path + "/publication", "{\"status\":\"PUBLISHED\"}").statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(sendAnonymous("GET", path).body(), "$.status")).isEqualTo("PUBLISHED");
        assertThat(send("PUT", path + "/publication", "{\"status\":\"DRAFT\"}").statusCode()).isEqualTo(200);
    }

    @Test
    void analysisCreationDateIsReturnedAndPreservedOnUpdate() throws Exception {
        String typeId = create("/analysis-types", "{\"name\":\"Fechas\"}");
        String body = "{\"name\":\"Prueba con fecha\",\"analysisTypeId\":" + typeId + "}";
        var created = send("POST", "/laboratory-analyses", body);
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(UUID.fromString(id(created)).version()).isEqualTo(4);
        assertThat(send("GET", "/laboratory-analyses/42", null).statusCode()).isEqualTo(400);
        String createdAt = JsonPath.read(created.body(), "$.createdAt");
        assertThat(java.time.Instant.parse(createdAt)).isNotNull();
        String path = "/laboratory-analyses/" + id(created);
        var updated = send("PUT", path, body);
        assertThat(updated.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(updated.body(), "$.createdAt")).isEqualTo(createdAt);
        assertThat((String) JsonPath.read(send("GET", path, null).body(), "$.createdAt")).isEqualTo(createdAt);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/analysis-types", "/roles"})
    void catalogCrud(String path) throws Exception {
        String body = "{\"name\":\"test-" + UUID.randomUUID().toString().substring(0, 8)
                + "\",\"description\":\"Descripción\"}";
        var created = send("POST", path, body);
        assertThat(created.statusCode()).isEqualTo(201);
        String itemPath = path + "/" + id(created);
        assertThat(created.headers().firstValue("Location")).contains(uri(itemPath).toString());
        assertThat(send("GET", itemPath, null).statusCode()).isEqualTo(200);
        assertThat(send("PUT", itemPath, body).statusCode()).isEqualTo(200);
        var list = send("GET", path + "?size=1", null);
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(list.body(), "$.size")).isEqualTo(1);
        assertThat(send("DELETE", itemPath, null).statusCode()).isEqualTo(204);
        assertThat(send("GET", itemPath, null).statusCode()).isEqualTo(404);
    }

    @Test
    void validatesRequestsAndReturnsProblemDetails() throws Exception {
        var invalid = send("POST", "/analysis-types", "{\"name\":\" \"}");
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(invalid.headers().firstValue("Content-Type").orElse("")).contains("application/problem+json");
        assertThat(invalid.body()).contains("\"errors\"", "\"name\"");
        assertThat(send("GET", "/analysis-types?page=-1", null).statusCode()).isEqualTo(400);
        assertThat(send("GET", "/analysis-types?size=101", null).statusCode()).isEqualTo(400);
        assertThat(send("GET", "/users/invalid-uuid", null).statusCode()).isEqualTo(400);
        assertThat(send("POST", "/laboratory-analyses",
                "{\"name\":\"Test\",\"analysisTypeId\":999999}").statusCode()).isEqualTo(404);
        assertThat(send("POST", "/analysis-types", "{broken-json").statusCode()).isEqualTo(400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"conditions", "indications", "interpretations"})
    void scopesDetailsToTheirAnalysisAndPreservesContentWhenArchiving(String resource) throws Exception {
        String typeId = create("/analysis-types", "{\"name\":\"Type\"}");
        String analysisId = create("/laboratory-analyses",
                "{\"name\":\"Análisis\",\"analysisTypeId\":" + typeId + "}");
        String otherId = create("/laboratory-analyses",
                "{\"name\":\"Otro análisis\",\"analysisTypeId\":" + typeId + "}");
        String field = resource.substring(0, resource.length() - 1);
        String path = "/laboratory-analyses/" + analysisId + "/" + resource;
        String oversized = "{\"" + field + "\":\"" + "x".repeat(251) + "\",\"displayOrder\":0}";
        assertThat(send("POST", path, oversized).statusCode()).isEqualTo(400);
        String body = "{\"" + field + "\":\"" + "x".repeat(250) + "\",\"displayOrder\":1}";
        String detailId = create(path, body);
        assertThat(send("GET", path + "/" + detailId, null).statusCode()).isEqualTo(200);
        assertThat(send("GET", "/laboratory-analyses/" + otherId + "/" + resource + "/" + detailId,
                null).statusCode()).isEqualTo(404);
        assertThat(send("PUT", path + "/" + detailId, body).statusCode()).isEqualTo(200);
        assertThat(send("PUT", path + "/" + detailId, oversized).statusCode()).isEqualTo(400);
        assertThat(send("GET", path, null).statusCode()).isEqualTo(200);
        assertThat(send("GET", "/laboratory-analyses/" + UUID.randomUUID() + "/" + resource, null).statusCode()).isEqualTo(404);
        assertThat(send("DELETE", "/laboratory-analyses/" + analysisId, null).statusCode()).isEqualTo(204);
        assertThat(send("GET", path + "/" + detailId, null).statusCode()).isEqualTo(200);
        assertThat(send("DELETE", path + "/" + detailId, null).statusCode()).isEqualTo(409);
        assertThat(send("DELETE", "/laboratory-analyses/" + analysisId, null).statusCode()).isEqualTo(204);
        assertThat(send("DELETE", "/analysis-types/" + typeId, null).statusCode()).isEqualTo(409);
    }

    @Test
    void userPasswordsAreHashedAndNeverReturnedAndRoleAssignmentIsIdempotent() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        String password = "test-password-123";
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"active\":true}";
        var created = send("POST", "/users", body);
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(created.body()).doesNotContain("password", password);
        UUID userId = UUID.fromString(id(created));
        var stored = users.findById(userId).orElseThrow();
        assertThat(stored.getPasswordHash()).isNotEqualTo(password);
        assertThat(passwordEncoder.matches(password, stored.getPasswordHash())).isTrue();
        assertThat(send("POST", "/users", body).statusCode()).isEqualTo(409);
        String roleId = create("/roles", "{\"name\":\"role-" +
                UUID.randomUUID().toString().substring(0, 8) + "\",\"description\":\"Role\"}");
        String relation = "/users/" + userId + "/roles/" + roleId;
        assertThat(send("PUT", relation, null).statusCode()).isEqualTo(204);
        assertThat(send("PUT", relation, null).statusCode()).isEqualTo(204);
        var roles = send("GET", "/users/" + userId + "/roles", null);
        assertThat(roles.statusCode()).isEqualTo(200);
        assertThat(((Number) JsonPath.read(roles.body(), "$.totalElements")).longValue()).isEqualTo(1);
        assertThat(send("DELETE", "/roles/" + roleId, null).statusCode()).isEqualTo(409);
        assertThat(send("GET", "/users/" + userId, null).body()).doesNotContain("password");
        assertThat(send("PUT", "/users/" + userId, body).statusCode()).isEqualTo(200);
        assertThat(send("DELETE", relation, null).statusCode()).isEqualTo(204);
        assertThat(send("DELETE", relation, null).statusCode()).isEqualTo(204);
    }

    @Test
    void profileUsesUserIdentityAndHasItsOwnLifecycle() throws Exception {
        String userId = create("/users", "{\"email\":\"" + UUID.randomUUID()
                + "@example.com\",\"password\":\"test-password-123\",\"active\":true}");
        String path = "/users/" + userId + "/profile";
        String body = "{\"firstName\":\"Ana\",\"lastName\":\"Pérez\",\"birthDate\":\"2000-01-01\"}";
        assertThat(send("GET", path, null).statusCode()).isEqualTo(404);
        var created = send("POST", path, body);
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat((String) JsonPath.read(created.body(), "$.userId")).isEqualTo(userId);
        assertThat(send("POST", path, body).statusCode()).isEqualTo(409);
        assertThat(send("PUT", path, body).statusCode()).isEqualTo(200);
        assertThat(send("DELETE", "/users/" + userId, null).statusCode()).isEqualTo(409);
        assertThat(send("DELETE", path, null).statusCode()).isEqualTo(204);
        assertThat(send("DELETE", "/users/" + userId, null).statusCode()).isEqualTo(204);
    }

    @Test
    void managesCatalogDataAndMultipleSampleTypesWithoutBreakingLegacyRequests() throws Exception {
        String typeId = create("/analysis-types", "{\"name\":\"Categoría visual\"}");
        var type = send("PUT", "/analysis-types/" + typeId, "{\"name\":\"Categoría visual editada\"}");
        assertThat(type.statusCode()).isEqualTo(200);
        assertThat(type.body()).doesNotContain("\"icon\"", "\"color\"");
        var samples = sendAnonymous("GET", "/sample-types?size=100");
        assertThat(samples.statusCode()).isEqualTo(200);
        assertThat(samples.body()).contains("Sangre total", "Suero", "Plasma", "Orina");
        assertThat(samples.body()).doesNotContain("\"icon\"", "\"color\"");
        String first = create("/sample-types", "{\"name\":\"Muestra A \" }");
        String second = create("/sample-types", "{\"name\":\"Muestra B\"}");
        String body = "{\"name\":\"Prueba con muestras\",\"analysisTypeId\":" + typeId;
        String analysisId = create("/laboratory-analyses", body + ",\"sampleTypeIds\":[" + first + "," + second + "," + first + "]}");
        var preserved = send("PUT", "/laboratory-analyses/" + analysisId, body + "}");
        assertThat(preserved.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<java.util.List<Number>>read(preserved.body(), "$.sampleTypeIds")).hasSize(2);
        assertThat(send("DELETE", "/sample-types/" + first, null).statusCode()).isEqualTo(409);
        assertThat(send("PUT", "/laboratory-analyses/" + analysisId, body + ",\"sampleTypeIds\":[999999]}").statusCode()).isEqualTo(404);
        assertThat(send("PUT", "/laboratory-analyses/" + analysisId, body + ",\"sampleTypeIds\":[0]}").statusCode()).isEqualTo(400);
        var cleared = send("PUT", "/laboratory-analyses/" + analysisId, body + ",\"sampleTypeIds\":[]}");
        assertThat(cleared.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<java.util.List<Number>>read(cleared.body(), "$.sampleTypeIds")).isEmpty();
        assertThat(send("DELETE", "/sample-types/" + first, null).statusCode()).isEqualTo(204);
        assertThat(send("PUT", "/sample-types/" + second, "{\"name\":\"Muestra editada\"}").statusCode()).isEqualTo(200);
        assertThat(send("PUT", "/laboratory-analyses/" + analysisId, body + ",\"sampleTypeIds\":[" + second + "]}").statusCode()).isEqualTo(200);
        assertThat(send("DELETE", "/laboratory-analyses/" + analysisId, null).statusCode()).isEqualTo(204);
        assertThat(sendAnonymous("GET", "/sample-types/" + second).statusCode()).isEqualTo(200);
        assertThat(send("DELETE", "/sample-types/" + second, null).statusCode()).isEqualTo(409);
    }

    @Test
    void archivesAndRestoresContentWithHistoryAndAudit() throws Exception {
        String type = create("/analysis-types", "{\"name\":\"Archivo\"}");
        String sample = create("/sample-types", "{\"name\":\"Muestra conservada\"}");
        String body = "{\"name\":\"Prueba archivada\",\"analysisTypeId\":" + type + ",\"sampleTypeIds\":[" + sample + "]}";
        String analysis = create("/laboratory-analyses", body);
        String path = "/laboratory-analyses/" + analysis;
        var details = new java.util.LinkedHashMap<String, String>();
        for (String resource : new String[] {"conditions", "indications", "interpretations"}) {
            String field = resource.substring(0, resource.length() - 1);
            details.put(resource, create(path + "/" + resource, "{\"" + field + "\":\"Contenido conservado\",\"displayOrder\":1}"));
        }
        assertThat(send("PUT", path + "/publication", "{\"status\":\"PUBLISHED\"}").statusCode()).isEqualTo(200);
        assertThat(send("POST", path + "/views", "{\"visitorId\":\"" + UUID.randomUUID() + "\"}").statusCode()).isEqualTo(204);
        for (int attempt = 0; attempt < 2; attempt++) assertThat(send("DELETE", path, null).statusCode()).isEqualTo(204);
        var archived = send("GET", path, null);
        assertThat(archived.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(archived.body(), "$.archivedAt")).isNotBlank();
        assertThat(JsonPath.<java.util.List<Number>>read(archived.body(), "$.sampleTypeIds")).extracting(Number::longValue).containsExactly(Long.valueOf(sample));
        assertThat(JsonPath.<java.util.List<String>>read(send("GET", "/laboratory-analyses?size=100", null).body(), "$.content[*].id")).doesNotContain(analysis);
        assertThat(JsonPath.<java.util.List<String>>read(send("GET", "/laboratory-analyses?archived=true&size=100", null).body(), "$.content[*].id")).contains(analysis);
        assertThat(sendAnonymous("GET", path).statusCode()).isEqualTo(404);
        assertThat(sendAnonymous("HEAD", path).statusCode()).isEqualTo(404);
        assertThat(sendAnonymous("GET", "/laboratory-analyses?archived=true").statusCode()).isIn(401, 403);
        assertThat(send("POST", path + "/views", "{\"visitorId\":\"" + UUID.randomUUID() + "\"}").statusCode()).isEqualTo(404);
        assertThat(JsonPath.<java.util.List<String>>read(sendAnonymous("GET", "/statistics/views/public-ranking").body(), "$[*].analysisId")).doesNotContain(analysis);
        assertThat(((Number) JsonPath.read(send("GET", "/statistics/views?analysisId=" + analysis, null).body(), "$.visits")).longValue()).isEqualTo(1);
        assertThat(send("PUT", path, body).statusCode()).isEqualTo(409);
        assertThat(send("PUT", path + "/publication", "{\"status\":\"PUBLISHED\"}").statusCode()).isEqualTo(409);
        for (var entry : details.entrySet()) {
            String detailPath = path + "/" + entry.getKey() + "/" + entry.getValue();
            assertThat(send("GET", detailPath, null).statusCode()).isEqualTo(200);
            assertThat(sendAnonymous("GET", detailPath).statusCode()).isEqualTo(404);
            assertThat(send("DELETE", detailPath, null).statusCode()).isEqualTo(409);
            String field = entry.getKey().substring(0, entry.getKey().length() - 1);
            String content = "{\"" + field + "\":\"Cambio bloqueado\",\"displayOrder\":2}";
            assertThat(send("PUT", detailPath, content).statusCode()).isEqualTo(409);
            assertThat(send("POST", path + "/" + entry.getKey(), content).statusCode()).isEqualTo(409);
        }
        var restored = send("PUT", path + "/restoration", null);
        assertThat(restored.statusCode()).isEqualTo(200);
        assertThat((Object) JsonPath.read(restored.body(), "$.archivedAt")).isNull();
        assertThat((String) JsonPath.read(restored.body(), "$.status")).isEqualTo("DRAFT");
        assertThat(send("PUT", path + "/restoration", null).statusCode()).isEqualTo(200);
        assertThat(sendAnonymous("GET", path).statusCode()).isEqualTo(404);
        for (var entry : details.entrySet()) assertThat(send("GET", path + "/" + entry.getKey() + "/" + entry.getValue(), null).body()).contains("Contenido conservado");
        for (String action : new String[] {"ARCHIVE", "RESTORE"}) {
            var history = send("GET", "/audit-logs?analysisId=" + analysis + "&action=" + action, null);
            assertThat(((Number) JsonPath.read(history.body(), "$.totalElements")).intValue()).isEqualTo(1);
            assertThat((String) JsonPath.read(history.body(), "$.content[0].actorEmail")).isEqualTo("api-test@example.com");
            assertThat((Object) JsonPath.read(history.body(), "$.content[0].beforeValues")).isNotNull();
            assertThat((Object) JsonPath.read(history.body(), "$.content[0].afterValues")).isNotNull();
        }
    }

    @Test
    void categoryCodesAreStableWhenTheDisplayNameChanges() throws Exception {
        var catalog = sendAnonymous("GET", "/analysis-types?size=100");
        Number categoryId = JsonPath.<java.util.List<Number>>read(catalog.body(), "$.content[?(@.code == 'HEMATOLOGY')].id").getFirst();
        var updated = send("PUT", "/analysis-types/" + categoryId, "{\"name\":\"Nombre modificado\",\"description\":\"Texto actualizado\"}");
        assertThat(updated.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(updated.body(), "$.code")).isEqualTo("HEMATOLOGY");
        assertThat(updated.body()).doesNotContain("\"icon\"", "\"color\"");
        assertThat(send("PUT", "/analysis-types/" + categoryId, "{\"name\":\"Hematología\"}").statusCode()).isEqualTo(200);
    }

    private String create(String path, String body) throws Exception {
        var response = send("POST", path, body);
        assertThat(response.statusCode()).withFailMessage(response.body()).isEqualTo(201);
        return id(response);
    }

    private String id(HttpResponse<String> response) {
        return JsonPath.read(response.body(), "$.id").toString();
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + "/api/v1" + path);
    }

    private HttpResponse<String> send(String method, String path, String body) throws Exception {
        String credentials = Base64.getEncoder().encodeToString(
                "api-test@example.com:test-admin-password".getBytes(StandardCharsets.UTF_8));
        var request = HttpRequest.newBuilder(uri(path))
                .header("Authorization", "Basic " + credentials)
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> sendAnonymous(String method, String path) throws Exception {
        var request = HttpRequest.newBuilder(uri(path))
                .method(method, HttpRequest.BodyPublishers.noBody()).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}

