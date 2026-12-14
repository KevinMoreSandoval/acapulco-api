package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import com.adarksolutions.acapulco_indications.security.Permission;
import com.adarksolutions.acapulco_indications.repository.UserRepository;
import com.adarksolutions.acapulco_indications.service.SecurityBootstrapService;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthorizationIntegrationTests {
    private static final String ADMIN_EMAIL = "api-test@example.com";
    private static final String ADMIN_PASSWORD = "test-admin-password";
    private static final String USER_PASSWORD = "example-password-1234";

    @LocalServerPort
    int port;
    @Autowired
    UserRepository users;
    @Autowired
    SecurityBootstrapService bootstrap;
    @Autowired
    com.adarksolutions.acapulco_indications.repository.RoleRepository roles;
    @Autowired
    com.adarksolutions.acapulco_indications.service.AnalysisTypeService analysisTypes;
    @Autowired
    org.springframework.transaction.PlatformTransactionManager transactionManager;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void authenticatesDatabaseUsersAndReturnsTheirRolesAndPermissions() throws Exception {
        Account viewer = createAccount(Set.of());
        var me = asUser(viewer, "GET", "/auth/me", null);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(me.body(), "$.email")).isEqualTo(viewer.email());
        assertThat((java.util.List<?>) JsonPath.read(me.body(), "$.permissions")).isEmpty();
        assertThat(asUser(viewer, "GET", "/users", null).statusCode()).isEqualTo(403);
        assertThat(request("GET", "/auth/me", null, viewer.email(), "wrong-password").statusCode())
                .isEqualTo(401);
        assertThat(request("GET", "/auth/me", null, null, null).statusCode()).isEqualTo(401);

        var admin = asAdmin("GET", "/auth/me", null);
        assertThat(admin.statusCode()).isEqualTo(200);
        java.util.List<String> permissions = JsonPath.read(admin.body(), "$.permissions");
        assertThat(permissions).contains("ROLES_PERMISSIONS_MANAGE", "USER_ROLES_MANAGE");
        java.util.List<String> roles = JsonPath.read(admin.body(), "$.roles");
        assertThat(roles).containsExactly("SUPER_ADMIN");
    }

    @Test
    void catalogEditorCannotManageUsersRolesOrGrantPrivileges() throws Exception {
        Account editor = createAccount(Set.of(Permission.CATALOG_CREATE,
                Permission.CATALOG_UPDATE, Permission.CATALOG_DELETE));
        var created = asUser(editor, "POST", "/analysis-types", "{\"name\":\"Área de ejemplo\"}");
        assertThat(created.statusCode()).isEqualTo(201);
        String path = "/analysis-types/" + id(created);
        assertThat(asUser(editor, "PUT", path, "{\"name\":\"Área actualizada\"}").statusCode()).isEqualTo(200);
        assertThat(asUser(editor, "DELETE", path, null).statusCode()).isEqualTo(204);
        assertThat(asUser(editor, "GET", "/users", null).statusCode()).isEqualTo(403);
        assertThat(asUser(editor, "POST", "/roles",
                "{\"name\":\"ESCALATED\",\"description\":\"Not allowed\"}").statusCode()).isEqualTo(403);
        assertThat(asUser(editor, "PUT", "/roles/" + editor.roleId() + "/permissions",
                permissionsBody(Set.of(Permission.ROLES_PERMISSIONS_MANAGE))).statusCode()).isEqualTo(403);
        assertThat(asUser(editor, "PUT", "/users/" + editor.id() + "/roles/" + editor.roleId(),
                null).statusCode()).isEqualTo(403);
    }

    @Test
    void permissionsAreSpecificAndChangesAndRoleRevocationApplyOnTheNextRequest() throws Exception {
        Account author = createAccount(Set.of(Permission.CATALOG_CREATE));
        var created = asUser(author, "POST", "/analysis-types", "{\"name\":\"Área\"}");
        assertThat(created.statusCode()).isEqualTo(201);
        String path = "/analysis-types/" + id(created);
        assertThat(asUser(author, "PUT", path, "{\"name\":\"Cambio\"}").statusCode()).isEqualTo(403);
        assertThat(asUser(author, "DELETE", path, null).statusCode()).isEqualTo(403);

        assertThat(asAdmin("PUT", "/roles/" + author.roleId() + "/permissions",
                permissionsBody(Set.of(Permission.CATALOG_UPDATE))).statusCode()).isEqualTo(200);
        assertThat(asUser(author, "POST", "/analysis-types", "{\"name\":\"Otra\"}").statusCode()).isEqualTo(403);
        assertThat(asUser(author, "PUT", path, "{\"name\":\"Cambio permitido\"}").statusCode()).isEqualTo(200);

        assertThat(asAdmin("DELETE", "/users/" + author.id() + "/roles/" + author.roleId(), null)
                .statusCode()).isEqualTo(204);
        assertThat(asUser(author, "PUT", path, "{\"name\":\"Cambio revocado\"}").statusCode()).isEqualTo(403);
    }

    @Test
    void combinesPermissionsFromMultipleRoles() throws Exception {
        Account account = createAccount(Set.of(Permission.CATALOG_CREATE));
        String extraRoleId = id(requireCreated(asAdmin("POST", "/roles", "{\"name\":\"read-" +
                UUID.randomUUID().toString().substring(0, 8) + "\",\"description\":\"Edición de catálogo\"}")));
        assertThat(asAdmin("PUT", "/roles/" + extraRoleId + "/permissions",
                permissionsBody(Set.of(Permission.CATALOG_UPDATE))).statusCode()).isEqualTo(200);
        assertThat(asAdmin("PUT", "/users/" + account.id() + "/roles/" + extraRoleId, null)
                .statusCode()).isEqualTo(204);
        assertThat(asUser(account, "GET", "/auth/me", null).statusCode()).isEqualTo(200);
        assertThat(asUser(account, "POST", "/analysis-types", "{\"name\":\"Área compartida\"}")
                .statusCode()).isEqualTo(201);
        var me = asUser(account, "GET", "/auth/me", null);
        assertThat(me.statusCode()).isEqualTo(200);
        java.util.List<String> permissions = JsonPath.read(me.body(), "$.permissions");
        assertThat(permissions).containsExactlyInAnyOrder("CATALOG_CREATE", "CATALOG_UPDATE");
    }

    @Test
    void inactiveUsersCannotAuthenticateAndPasswordChangesTakeEffect() throws Exception {
        Account account = createAccount(Set.of(Permission.USERS_READ));
        String body = userBody(account.email(), USER_PASSWORD, false);
        assertThat(asAdmin("PUT", "/users/" + account.id(), body).statusCode()).isEqualTo(200);
        assertThat(asUser(account, "GET", "/auth/me", null).statusCode()).isEqualTo(401);
        assertThat(request("GET", "/analysis-types", null, null, null).statusCode()).isEqualTo(200);

        String newPassword = "changed-password-1234";
        assertThat(asAdmin("PUT", "/users/" + account.id(),
                userBody(account.email(), newPassword, true)).statusCode()).isEqualTo(200);
        assertThat(asUser(account, "GET", "/auth/me", null).statusCode()).isEqualTo(401);
        assertThat(request("GET", "/auth/me", null, account.email(), newPassword).statusCode()).isEqualTo(200);
    }

    @Test
    void validatesPermissionCodesAndProtectsThePermissionCatalog() throws Exception {
        Account viewer = createAccount(Set.of());
        assertThat(asAdmin("GET", "/permissions", null).statusCode()).isEqualTo(200);
        assertThat(asUser(viewer, "GET", "/permissions", null).statusCode()).isEqualTo(403);
        assertThat(asAdmin("PUT", "/roles/" + viewer.roleId() + "/permissions",
                "{\"permissions\":[\"UNKNOWN_PERMISSION\"]}").statusCode()).isEqualTo(400);
        assertThat(asAdmin("PUT", "/roles/" + viewer.roleId() + "/permissions",
                "{\"permissions\":[null]}").statusCode()).isEqualTo(400);
    }

    @Test
    void staffHasCatalogPermissionsButCannotManageAccountsOrRoles() throws Exception {
        Account staff = createStaffAccount();
        var identity = asUser(staff, "GET", "/auth/me", null);
        assertThat(identity.statusCode()).isEqualTo(200);
        java.util.List<String> roleNames = JsonPath.read(identity.body(), "$.roles");
        assertThat(roleNames).containsExactly("ADMIN");
        java.util.List<String> permissions = JsonPath.read(identity.body(), "$.permissions");
        assertThat(permissions).containsExactlyInAnyOrder("CATALOG_CREATE", "CATALOG_UPDATE",
                "CATALOG_DELETE", "CATALOG_READ_DRAFTS", "CATALOG_PUBLISH");
        assertThat(asUser(staff, "GET", "/users", null).statusCode()).isEqualTo(403);
        assertThat(asUser(staff, "POST", "/users", userBody("other@example.com", USER_PASSWORD, true))
                .statusCode()).isEqualTo(403);
        assertThat(asUser(staff, "PUT", "/users/" + staff.id(), userBody(staff.email(), USER_PASSWORD, true))
                .statusCode()).isEqualTo(403);
        assertThat(asUser(staff, "GET", "/roles", null).statusCode()).isEqualTo(403);
        assertThat(asUser(staff, "PUT", "/users/" + staff.id() + "/roles/" + staff.roleId(), null)
                .statusCode()).isEqualTo(403);
        assertThat(asUser(staff, "PUT", "/roles/" + staff.roleId() + "/permissions", "{\"permissions\":[]}")
                .statusCode()).isEqualTo(403);

        String typeId = id(requireCreated(asUser(staff, "POST", "/analysis-types", "{\"name\":\"Área del laboratorio\"}")));
        var created = requireCreated(asUser(staff, "POST", "/laboratory-analyses",
                "{\"name\":\"Prueba\",\"analysisTypeId\":" + typeId + "}"));
        String path = "/laboratory-analyses/" + id(created);
        assertThat((String) JsonPath.read(created.body(), "$.status")).isEqualTo("DRAFT");
        assertThat(asUser(staff, "GET", path, null).statusCode()).isEqualTo(200);
        var details = new java.util.LinkedHashMap<String, String>();
        for (String resource : new String[] {"conditions", "indications", "interpretations"}) {
            String field = resource.substring(0, resource.length() - 1);
            details.put(resource, id(requireCreated(asUser(staff, "POST", path + "/" + resource,
                    "{\"" + field + "\":\"Contenido para publicar\",\"displayOrder\":0}"))));
        }
        assertThat(asUser(staff, "PUT", path + "/publication", "{\"status\":\"PUBLISHED\"}")
                .statusCode()).isEqualTo(200);
        assertThat(request("GET", path, null, null, null).statusCode()).isEqualTo(200);
        for (var detail : details.entrySet()) {
            assertThat(asUser(staff, "DELETE", path + "/" + detail.getKey() + "/" + detail.getValue(), null)
                    .statusCode()).isEqualTo(204);
        }
        assertThat(asUser(staff, "DELETE", path, null).statusCode()).isEqualTo(204);
    }

    @Test
    void draftAnalysesAndAllTheirDetailsAreHiddenFromPatients() throws Exception {
        Account staff = createStaffAccount();
        String typeId = id(requireCreated(asAdmin("POST", "/analysis-types", "{\"name\":\"Área\"}")));
        String analysisId = id(requireCreated(asAdmin("POST", "/laboratory-analyses",
                "{\"name\":\"Prueba oculta\",\"analysisTypeId\":" + typeId + "}")));
        String path = "/laboratory-analyses/" + analysisId;
        var details = new java.util.LinkedHashMap<String, String>();
        for (String resource : new String[] {"conditions", "indications", "interpretations"}) {
            String field = resource.substring(0, resource.length() - 1);
            String detailId = id(requireCreated(asUser(staff, "POST", path + "/" + resource,
                    "{\"" + field + "\":\"Contenido de borrador\",\"displayOrder\":0}")));
            details.put(resource, detailId);
            assertThat(request("GET", path + "/" + resource, null, null, null).statusCode()).isEqualTo(404);
            assertThat(request("GET", path + "/" + resource + "/" + detailId, null, null, null).statusCode())
                    .isEqualTo(404);
            assertThat(asUser(staff, "GET", path + "/" + resource + "/" + detailId, null).statusCode()).isEqualTo(200);
        }
        assertThat(request("GET", path, null, null, null).statusCode()).isEqualTo(404);
        assertThat(request("HEAD", path, null, null, null).statusCode()).isEqualTo(404);
        var hiddenList = request("GET", "/laboratory-analyses?size=100", null, null, null);
        assertThat(hiddenList.statusCode()).isEqualTo(200);
        java.util.List<String> hiddenIds = JsonPath.read(hiddenList.body(), "$.content[*].id");
        assertThat(hiddenIds).doesNotContain(analysisId);

        assertThat(asUser(staff, "PUT", path + "/publication", "{\"status\":\"PUBLISHED\"}").statusCode()).isEqualTo(200);
        assertThat(request("GET", path, null, null, null).statusCode()).isEqualTo(200);
        var publicList = request("GET", "/laboratory-analyses?size=100", null, null, null);
        java.util.List<String> publicIds = JsonPath.read(publicList.body(), "$.content[*].id");
        assertThat(publicIds).contains(analysisId);
        for (var detail : details.entrySet()) {
            assertThat(request("GET", path + "/" + detail.getKey(), null, null, null).statusCode()).isEqualTo(200);
            assertThat(request("GET", path + "/" + detail.getKey() + "/" + detail.getValue(), null, null, null)
                    .statusCode()).isEqualTo(200);
        }
        assertThat(asUser(staff, "PUT", path + "/publication", "{\"status\":\"DRAFT\"}").statusCode()).isEqualTo(200);
        for (String resource : details.keySet()) {
            assertThat(request("GET", path + "/" + resource, null, null, null).statusCode()).isEqualTo(404);
        }
        assertThat(request("GET", path, null, null, null).statusCode()).isEqualTo(404);
    }

    @Test
    void publicationRequiresItsOwnPermissionAndCannotBeChangedThroughNormalUpdate() throws Exception {
        Account writer = createAccount(Set.of(Permission.CATALOG_UPDATE));
        String typeId = id(requireCreated(asAdmin("POST", "/analysis-types", "{\"name\":\"Área\"}")));
        String analysisId = id(requireCreated(asAdmin("POST", "/laboratory-analyses",
                "{\"name\":\"Borrador\",\"analysisTypeId\":" + typeId + "}")));
        String path = "/laboratory-analyses/" + analysisId;
        assertThat(request("PUT", path + "/publication", "{\"status\":\"PUBLISHED\"}", null, null)
                .statusCode()).isEqualTo(401);
        assertThat(asUser(writer, "PUT", path + "/publication", "{\"status\":\"PUBLISHED\"}")
                .statusCode()).isEqualTo(403);
        var normalUpdate = asUser(writer, "PUT", path,
                "{\"name\":\"Borrador actualizado\",\"analysisTypeId\":" + typeId + ",\"status\":\"PUBLISHED\"}");
        assertThat(normalUpdate.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(normalUpdate.body(), "$.status")).isEqualTo("DRAFT");
        assertThat(request("GET", path, null, null, null).statusCode()).isEqualTo(404);
        assertThat(asAdmin("PUT", path + "/publication", "{\"status\":\"INVALID\"}").statusCode()).isEqualTo(400);
    }

    @Test
    void accountAdministrationRequiresSuperAdminEvenWhenAnotherRoleHasManagementPermissions() throws Exception {
        Account custom = createAccount(java.util.EnumSet.allOf(Permission.class));
        assertThat(asUser(custom, "GET", "/users", null).statusCode()).isEqualTo(403);
        assertThat(asUser(custom, "GET", "/roles", null).statusCode()).isEqualTo(403);
        assertThat(asUser(custom, "PUT", "/roles/" + custom.roleId() + "/permissions", "{\"permissions\":[]}")
                .statusCode()).isEqualTo(403);
        assertThat(asAdmin("GET", "/users", null).statusCode()).isEqualTo(200);
    }

    @Test
    void auditKeepsBeforeAndAfterValuesAndSurvivesResourceDeletion() throws Exception {
        var created = requireCreated(asAdmin("POST", "/analysis-types", "{\"name\":\"Nombre original\"}"));
        String resourceId = id(created);
        String path = "/analysis-types/" + resourceId;
        assertThat(asAdmin("PUT", path, "{\"name\":\"Nombre actualizado\"}").statusCode()).isEqualTo(200);
        assertThat(asAdmin("DELETE", path, null).statusCode()).isEqualTo(204);
        var history = asAdmin("GET", "/audit-logs?resource=analysis-types&resourceId=" + resourceId, null);
        assertThat(history.statusCode()).isEqualTo(200);
        assertThat(((Number) JsonPath.read(history.body(), "$.totalElements")).intValue()).isEqualTo(3);
        java.util.List<String> actions = JsonPath.read(history.body(), "$.content[*].action");
        assertThat(actions).containsExactly("DELETE", "UPDATE", "CREATE");
        assertThat((String) JsonPath.read(history.body(), "$.content[1].beforeValues.name")).isEqualTo("Nombre original");
        assertThat((String) JsonPath.read(history.body(), "$.content[1].afterValues.name")).isEqualTo("Nombre actualizado");
        assertThat((String) JsonPath.read(history.body(), "$.content[0].actorEmail")).isEqualTo(ADMIN_EMAIL);
        String actorId = users.findByEmailIgnoreCase(ADMIN_EMAIL).orElseThrow().getId().toString();
        assertThat((String) JsonPath.read(history.body(), "$.content[0].actorId")).isEqualTo(actorId);
        assertThat((String) JsonPath.read(history.body(), "$.content[0].requestMethod")).isEqualTo("DELETE");
        assertThat((String) JsonPath.read(history.body(), "$.content[0].requestPath")).isEqualTo("/api/v1" + path);
        String entryId = JsonPath.read(history.body(), "$.content[0].id").toString();
        assertThat(asAdmin("GET", "/audit-logs/" + entryId, null).statusCode()).isEqualTo(200);
        assertThat(asAdmin("PUT", "/audit-logs/" + entryId, "{}").statusCode()).isEqualTo(403);
        assertThat(asAdmin("DELETE", "/audit-logs/" + entryId, null).statusCode()).isEqualTo(403);
        assertThat(asAdmin("GET", "/audit-logs?resource=analysis-types&resourceId=" + resourceId
                + "&action=UPDATE&actorId=" + actorId, null).statusCode()).isEqualTo(200);
    }

    @Test
    void auditIsPrivateAndValidatesItsFilters() throws Exception {
        Account staff = createStaffAccount();
        assertThat(request("GET", "/audit-logs", null, null, null).statusCode()).isEqualTo(401);
        assertThat(asUser(staff, "GET", "/audit-logs", null).statusCode()).isEqualTo(403);
        assertThat(asUser(staff, "GET", "/audit-logs/1", null).statusCode()).isEqualTo(403);
        assertThat(asAdmin("GET", "/audit-logs?size=101", null).statusCode()).isEqualTo(400);
        assertThat(asAdmin("GET", "/audit-logs?from=2026-11-30T00:00:00Z&to=2026-11-29T00:00:00Z", null)
                .statusCode()).isEqualTo(400);
        assertThat(asAdmin("GET", "/audit-logs/999999999", null).statusCode()).isEqualTo(404);
        var system = asAdmin("GET", "/audit-logs?action=INITIALIZE_SECURITY", null);
        assertThat(system.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(system.body(), "$.content[0].actorEmail")).isEqualTo("SYSTEM");
    }

    @Test
    void auditGroupsAnalysisDetailsAndPublicationHistory() throws Exception {
        String typeId = id(requireCreated(asAdmin("POST", "/analysis-types", "{\"name\":\"Área auditada\"}")));
        String analysisId = id(requireCreated(asAdmin("POST", "/laboratory-analyses",
                "{\"name\":\"Prueba auditada\",\"analysisTypeId\":" + typeId + "}")));
        String path = "/laboratory-analyses/" + analysisId;
        var details = new java.util.LinkedHashMap<String, String>();
        for (String resource : new String[] {"conditions", "indications", "interpretations"}) {
            String field = resource.substring(0, resource.length() - 1);
            String detailId = id(requireCreated(asAdmin("POST", path + "/" + resource,
                    "{\"" + field + "\":\"Texto inicial\",\"displayOrder\":0}")));
            assertThat(asAdmin("PUT", path + "/" + resource + "/" + detailId,
                    "{\"" + field + "\":\"Texto editado\",\"displayOrder\":1}").statusCode()).isEqualTo(200);
            details.put(resource, detailId);
        }
        assertThat(asAdmin("PUT", path + "/publication", "{\"status\":\"PUBLISHED\"}").statusCode()).isEqualTo(200);
        assertThat(asAdmin("PUT", path + "/publication", "{\"status\":\"PUBLISHED\"}").statusCode()).isEqualTo(200);
        assertThat(asAdmin("PUT", path + "/publication", "{\"status\":\"DRAFT\"}").statusCode()).isEqualTo(200);
        for (var detail : details.entrySet()) {
            assertThat(asAdmin("DELETE", path + "/" + detail.getKey() + "/" + detail.getValue(), null)
                    .statusCode()).isEqualTo(204);
        }
        assertThat(asAdmin("DELETE", path, null).statusCode()).isEqualTo(204);
        var history = asAdmin("GET", "/audit-logs?analysisId=" + analysisId + "&size=100", null);
        assertThat(history.statusCode()).isEqualTo(200);
        assertThat(((Number) JsonPath.read(history.body(), "$.totalElements")).intValue()).isEqualTo(13);
        java.util.List<String> actions = JsonPath.read(history.body(), "$.content[*].action");
        assertThat(actions).contains("PUBLISH", "UNPUBLISH", "CREATE", "UPDATE", "DELETE");
        var publication = asAdmin("GET", "/audit-logs?analysisId=" + analysisId + "&action=PUBLISH", null);
        assertThat((String) JsonPath.read(publication.body(), "$.content[0].beforeValues.status")).isEqualTo("DRAFT");
        assertThat((String) JsonPath.read(publication.body(), "$.content[0].afterValues.status")).isEqualTo("PUBLISHED");
    }

    @Test
    void laboratoryStaffCannotReadOrRestoreArchivedAnalyses() throws Exception {
        Account laboratoryAdmin = createStaffAccount();
        Account writer = createAccount(Set.of(Permission.CATALOG_UPDATE, Permission.CATALOG_READ_DRAFTS));
        Account archivist = createAccount(Set.of(Permission.CATALOG_DELETE, Permission.CATALOG_READ_DRAFTS));
        String typeId = id(requireCreated(asAdmin("POST", "/analysis-types", "{\"name\":\"Archivo autorizado\"}")));
        String analysisId = id(requireCreated(asAdmin("POST", "/laboratory-analyses",
                "{\"name\":\"Archivo protegido\",\"analysisTypeId\":" + typeId + "}")));
        String path = "/laboratory-analyses/" + analysisId;
        assertThat(asUser(archivist, "DELETE", path, null).statusCode()).isEqualTo(204);
        assertThat(asUser(archivist, "GET", path, null).statusCode()).isEqualTo(404);
        assertThat(asUser(archivist, "HEAD", path, null).statusCode()).isEqualTo(404);
        assertThat(asUser(archivist, "GET", path + "/conditions", null).statusCode()).isEqualTo(404);
        assertThat(asUser(archivist, "GET", "/laboratory-analyses?archived=true", null).statusCode()).isEqualTo(403);
        assertThat(asUser(laboratoryAdmin, "GET", path, null).statusCode()).isEqualTo(404);
        assertThat(asUser(laboratoryAdmin, "GET", "/laboratory-analyses?archived=true", null).statusCode()).isEqualTo(403);
        assertThat(asUser(laboratoryAdmin, "PUT", path + "/restoration", null).statusCode()).isEqualTo(403);
        assertThat(request("PUT", path + "/restoration", null, null, null).statusCode()).isEqualTo(401);
        assertThat(asUser(writer, "PUT", path + "/restoration", null).statusCode()).isEqualTo(403);
        assertThat(asUser(archivist, "PUT", path + "/restoration", null).statusCode()).isEqualTo(403);
        assertThat(asAdmin("GET", path, null).statusCode()).isEqualTo(200);
        assertThat(asAdmin("PUT", path + "/restoration", null).statusCode()).isEqualTo(200);
        assertThat(asUser(archivist, "GET", path, null).statusCode()).isEqualTo(200);
    }

    @Test
    void auditRecordsRoleChangesWithoutDuplicateAssignmentsOrCredentials() throws Exception {
        Account account = createAccount(Set.of(Permission.CATALOG_CREATE));
        String assignmentPath = "/users/" + account.id() + "/roles/" + account.roleId();
        assertThat(asAdmin("PUT", assignmentPath, null).statusCode()).isEqualTo(204);
        assertThat(asAdmin("DELETE", assignmentPath, null).statusCode()).isEqualTo(204);
        assertThat(asAdmin("DELETE", assignmentPath, null).statusCode()).isEqualTo(204);
        var assignments = asAdmin("GET", "/audit-logs?resource=user-roles&resourceId="
                + account.id() + ":" + account.roleId(), null);
        assertThat(((Number) JsonPath.read(assignments.body(), "$.totalElements")).intValue()).isEqualTo(2);
        java.util.List<String> actions = JsonPath.read(assignments.body(), "$.content[*].action");
        assertThat(actions).containsExactly("REVOKE_ROLE", "ASSIGN_ROLE");
        assertThat(asAdmin("PUT", "/roles/" + account.roleId() + "/permissions",
                permissionsBody(Set.of(Permission.CATALOG_UPDATE))).statusCode()).isEqualTo(200);
        assertThat(asAdmin("PUT", "/roles/" + account.roleId() + "/permissions",
                permissionsBody(Set.of(Permission.CATALOG_UPDATE))).statusCode()).isEqualTo(200);
        var permissions = asAdmin("GET", "/audit-logs?resource=role-permissions&resourceId=" + account.roleId(), null);
        assertThat(((Number) JsonPath.read(permissions.body(), "$.totalElements")).intValue()).isEqualTo(2);
        assertThat(asAdmin("PUT", "/users/" + account.id(), userBody(account.email(), USER_PASSWORD, false))
                .statusCode()).isEqualTo(200);
        var history = asAdmin("GET", "/audit-logs?resource=users&resourceId=" + account.id(), null);
        assertThat(history.statusCode()).isEqualTo(200);
        String hash = users.findById(UUID.fromString(account.id())).orElseThrow().getPasswordHash();
        assertThat(history.body()).doesNotContain(USER_PASSWORD, hash, "passwordHash", "\"password\":");
        assertThat((Boolean) JsonPath.read(history.body(), "$.content[0].credentialsChanged")).isTrue();
        assertThat((Boolean) JsonPath.read(history.body(), "$.content[0].afterValues.active")).isFalse();
        assertThat(asAdmin("DELETE", "/users/" + account.id(), null).statusCode()).isEqualTo(204);
        assertThat(asAdmin("GET", "/audit-logs?resource=users&resourceId=" + account.id(), null).statusCode()).isEqualTo(200);
    }

    @Test
    void auditRedactsSensitiveProfileData() throws Exception {
        Account account = createAccount(Set.of());
        var profile = asAdmin("POST", "/users/" + account.id() + "/profile",
                "{\"firstName\":\"Ana\",\"lastName\":\"Pérez\",\"documentNumber\":\"98765432\","
                + "\"phoneNumber\":\"999111222\",\"birthDate\":\"2000-01-01\"}");
        assertThat(profile.statusCode()).isEqualTo(201);
        var history = asAdmin("GET", "/audit-logs?resource=user-profiles&resourceId=" + account.id(), null);
        assertThat(history.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(history.body(), "$.content[0].afterValues.firstName")).isEqualTo("Ana");
        assertThat(history.body()).doesNotContain("98765432", "999111222", "2000-01-01", "documentNumber", "phoneNumber");
    }

    @Test
    void auditAndBusinessChangeRollbackTogetherAndFailedDeletesAreNotLoggedAsSuccessful() throws Exception {
        var template = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        Long rolledBackId = template.execute(status -> {
            var response = analysisTypes.create(new com.adarksolutions.acapulco_indications.dto.request.AnalysisTypeRequest(
                    "Cambio que se revierte", null));
            status.setRollbackOnly();
            return response.id();
        });
        assertThat(asAdmin("GET", "/analysis-types/" + rolledBackId, null).statusCode()).isEqualTo(404);
        var rolledBackHistory = asAdmin("GET", "/audit-logs?resource=analysis-types&resourceId=" + rolledBackId, null);
        assertThat(((Number) JsonPath.read(rolledBackHistory.body(), "$.totalElements")).intValue()).isZero();

        String typeId = id(requireCreated(asAdmin("POST", "/analysis-types", "{\"name\":\"Área referenciada\"}")));
        requireCreated(asAdmin("POST", "/laboratory-analyses",
                "{\"name\":\"Prueba\",\"analysisTypeId\":" + typeId + "}"));
        assertThat(asAdmin("DELETE", "/analysis-types/" + typeId, null).statusCode()).isEqualTo(409);
        var history = asAdmin("GET", "/audit-logs?resource=analysis-types&resourceId=" + typeId + "&action=DELETE", null);
        assertThat(((Number) JsonPath.read(history.body(), "$.totalElements")).intValue()).isZero();
    }

    @Test
    void bootstrapDoesNotResetExistingUsersOrCredentials() {
        var before = users.findByEmailIgnoreCase(ADMIN_EMAIL).orElseThrow();
        String passwordHash = before.getPasswordHash();
        bootstrap.initialize("another-admin@example.com", "another-password-1234");
        assertThat(users.findByEmailIgnoreCase("another-admin@example.com")).isEmpty();
        assertThat(users.findByEmailIgnoreCase(ADMIN_EMAIL).orElseThrow().getPasswordHash())
                .isEqualTo(passwordHash);
    }

    private Account createStaffAccount() throws Exception {
        String roleId = roles.findByName("ADMIN").orElseThrow().getId().toString();
        String email = UUID.randomUUID() + "@example.com";
        String userId = id(requireCreated(asAdmin("POST", "/users", userBody(email, USER_PASSWORD, true))));
        assertThat(asAdmin("PUT", "/users/" + userId + "/roles/" + roleId, null).statusCode()).isEqualTo(204);
        return new Account(email, userId, roleId);
    }

    private Account createAccount(Set<Permission> permissions) throws Exception {
        String roleId = id(requireCreated(asAdmin("POST", "/roles", "{\"name\":\"test-" +
                UUID.randomUUID().toString().substring(0, 8) + "\",\"description\":\"Rol de prueba\"}")));
        assertThat(asAdmin("PUT", "/roles/" + roleId + "/permissions", permissionsBody(permissions))
                .statusCode()).isEqualTo(200);
        String email = UUID.randomUUID() + "@example.com";
        String userId = id(requireCreated(asAdmin("POST", "/users", userBody(email, USER_PASSWORD, true))));
        assertThat(asAdmin("PUT", "/users/" + userId + "/roles/" + roleId, null).statusCode()).isEqualTo(204);
        return new Account(email, userId, roleId);
    }

    private HttpResponse<String> requireCreated(HttpResponse<String> response) {
        assertThat(response.statusCode()).withFailMessage(response.body()).isEqualTo(201);
        return response;
    }

    private String permissionsBody(Set<Permission> permissions) {
        return "{\"permissions\":[" + permissions.stream().map(p -> "\"" + p.name() + "\"")
                .collect(Collectors.joining(",")) + "]}";
    }

    private String userBody(String email, String password, boolean active) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"active\":" + active + "}";
    }

    private String id(HttpResponse<String> response) {
        return JsonPath.read(response.body(), "$.id").toString();
    }

    private HttpResponse<String> asAdmin(String method, String path, String body) throws Exception {
        return request(method, path, body, ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    private HttpResponse<String> asUser(Account account, String method, String path, String body) throws Exception {
        return request(method, path, body, account.email(), USER_PASSWORD);
    }

    private HttpResponse<String> request(String method, String path, String body,
            String email, String password) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .header("Content-Type", "application/json");
        if (email != null) {
            builder.header("Authorization", "Basic " + Base64.getEncoder().encodeToString(
                    (email + ":" + password).getBytes(StandardCharsets.UTF_8)));
        }
        return client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private record Account(String email, String id, String roleId) {}
}
