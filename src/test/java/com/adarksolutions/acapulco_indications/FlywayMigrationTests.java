package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class FlywayMigrationTests {
    private String url;
    private String user;
    private String schema;
    private Connection connection;

    @BeforeEach
    void isolatedSchema() throws Exception {
        // Optional override is intended only for a disposable PostgreSQL test instance.
        url = System.getProperty("test.flyway.jdbc-url", "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        user = System.getProperty("test.flyway.user", "sa");
        schema = "flyway_test_" + UUID.randomUUID().toString().replace("-", "");
        connection = DriverManager.getConnection(url, user, "");
        connection.createStatement().execute("CREATE SCHEMA \"" + schema + "\"");
        connection.setSchema(schema);
    }

    @AfterEach
    void removeOnlyTestSchema() throws Exception {
        if (connection != null) {
            try (Connection database = connection) {
                database.createStatement().execute("DROP SCHEMA \"" + schema + "\" CASCADE");
            }
        }
    }

    private Flyway flyway(boolean adoptExisting) {
        return Flyway.configure().dataSource(url, user, "").defaultSchema(schema).schemas(schema)
                .locations("classpath:db/migration").baselineOnMigrate(adoptExisting).baselineVersion("1")
                .validateMigrationNaming(true).cleanDisabled(true).load();
    }

    private void script(String name) {
        ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/migration/" + name));
    }

    @Test
    void migratesEmptyDatabaseAndSecondStartupIsANoop() throws Exception {
        Flyway flyway = flyway(false);
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(11);
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("11");
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        flyway.validate();
        connection.createStatement().executeQuery("SELECT created_at FROM laboratory_analysis").close();
        connection.createStatement().executeQuery("SELECT token_hash FROM access_tokens").close();
        connection.createStatement().executeQuery("SELECT token_hash FROM password_setup_invitations").close();
        try (var result = connection.createStatement().executeQuery("SELECT COUNT(*) FROM information_schema.columns WHERE LOWER(table_schema) = '" + schema + "' AND LOWER(table_name) IN ('analysis_types', 'sample_types') AND LOWER(column_name) IN ('icon', 'color')")) {
            assertThat(result.next()).isTrue(); assertThat(result.getInt(1)).isZero();
        }
        assertThatThrownBy(flyway::clean).isInstanceOf(FlywayException.class).hasMessageContaining("cleanDisabled");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void adoptsLegacySchemaPreservingOtherDataAndRemovingInstructions(boolean manualScriptsAlreadyApplied) throws Exception {
        script("V1__initial_schema.sql");
        connection.createStatement().executeUpdate("INSERT INTO analysis_types (id, name) VALUES (41, 'Categoría existente')");
        connection.createStatement().executeUpdate("INSERT INTO laboratory_analysis (id, name, analysis_type_id, status) VALUES (42, 'Prueba existente', 41, 'PUBLISHED')");
        connection.createStatement().executeUpdate("INSERT INTO laboratory_analysis_instructions (laboratory_analysis_id, instruction, display_order) VALUES (42, 'Conservar contenido', 0)");
        connection.createStatement().executeUpdate("INSERT INTO users (id, email, password, is_active, created_at, updated_at) VALUES ('00000000-0000-0000-0000-000000000001', 'existing@example.com', 'existing-hash', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
        if (manualScriptsAlreadyApplied) {
            script("V2__access_tokens.sql");
            script("V3__laboratory_analysis_created_at.sql");
            connection.createStatement().executeUpdate("UPDATE laboratory_analysis SET created_at = TIMESTAMP WITH TIME ZONE '2026-12-01 12:00:00+00'");
            connection.createStatement().executeUpdate("INSERT INTO access_tokens (token_hash, user_id, credential_fingerprint, expires_at) VALUES ('existing-token', '00000000-0000-0000-0000-000000000001', 'existing-fingerprint', CURRENT_TIMESTAMP)");
        }
        Flyway flyway = flyway(true);
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(10);
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("11");
        try (var result = connection.createStatement().executeQuery("SELECT a.id, a.status, a.created_at, t.name FROM laboratory_analysis a JOIN analysis_types t ON t.id = a.analysis_type_id")) {
            assertThat(result.next()).isTrue();
            assertThat(result.getObject(1, UUID.class)).isEqualTo(db.migration.V9__laboratory_analysis_uuid.legacyId(42));
            assertThat(result.getString(2)).isEqualTo("PUBLISHED");
            assertThat(result.getObject(3) != null).isEqualTo(manualScriptsAlreadyApplied);
            assertThat(result.getString(4)).isEqualTo("Categoría existente");
        }
        try (var result = connection.createStatement().executeQuery("SELECT password FROM users")) {
            assertThat(result.next()).isTrue(); assertThat(result.getString(1)).isEqualTo("existing-hash");
        }
        try (var result = connection.createStatement().executeQuery("SELECT COUNT(*) FROM information_schema.tables WHERE LOWER(table_schema) = '"
                + schema + "' AND LOWER(table_name) = 'laboratory_analysis_instructions'")) {
            assertThat(result.next()).isTrue(); assertThat(result.getInt(1)).isZero();
        }
        try (var result = connection.createStatement().executeQuery("SELECT COUNT(*) FROM access_tokens")) {
            assertThat(result.next()).isTrue(); assertThat(result.getInt(1)).isEqualTo(manualScriptsAlreadyApplied ? 1 : 0);
        }
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }

    @Test
    void seedsCatalogsWithoutDuplicatingNamesOrOverwritingExistingData() throws Exception {
        Flyway.configure().dataSource(url, user, "").defaultSchema(schema).schemas(schema)
                .locations("classpath:db/migration").target("3").load().migrate();
        connection.createStatement().executeUpdate("INSERT INTO analysis_types (id, name) VALUES (41, ' HEMATOLOGÍA ')");
        connection.createStatement().executeUpdate("INSERT INTO analysis_types (id, name, description) VALUES (42, 'Bioquímica', 'Descripción existente')");
        assertThat(flyway(false).migrate().migrationsExecuted).isEqualTo(8);
        script("V4__seed_analysis_types.sql");
        script("V6__seed_sample_types.sql");
        try (var result = connection.createStatement().executeQuery("SELECT COUNT(*) FROM analysis_types")) {
            assertThat(result.next()).isTrue(); assertThat(result.getInt(1)).isEqualTo(7);
        }
        try (var result = connection.createStatement().executeQuery("SELECT name, code FROM analysis_types WHERE id = 41")) {
            assertThat(result.next()).isTrue(); assertThat(result.getString(1)).isEqualTo(" HEMATOLOGÍA ");
            assertThat(result.getString(2)).isEqualTo("HEMATOLOGY");
        }
        try (var result = connection.createStatement().executeQuery("SELECT description FROM analysis_types WHERE id = 42")) {
            assertThat(result.next()).isTrue(); assertThat(result.getString(1)).isEqualTo("Descripción existente");
        }
        try (var result = connection.createStatement().executeQuery("SELECT COUNT(*) FROM sample_types")) {
            assertThat(result.next()).isTrue(); assertThat(result.getInt(1)).isEqualTo(8);
        }
        try (var result = connection.createStatement().executeQuery("SELECT COUNT(*) FROM laboratory_analysis_sample_types")) {
            assertThat(result.next()).isTrue(); assertThat(result.getInt(1)).isZero();
        }
    }

    @Test
    void convertsExistingRelationsAndDeletedAnalysisHistoryToUuid() throws Exception {
        Flyway.configure().dataSource(url, user, "").defaultSchema(schema).schemas(schema)
                .locations("classpath:db/migration").target("8").load().migrate();
        connection.createStatement().executeUpdate("INSERT INTO laboratory_analysis (id, name, status) VALUES (42, 'Prueba existente', 'DRAFT')");
        for (String resource : new String[] {"conditions", "indications", "interpretations"}) {
            String field = resource.substring(0, resource.length() - 1);
            connection.createStatement().executeUpdate("INSERT INTO laboratory_analysis_" + resource
                    + " (laboratory_analysis_id, " + field + ", display_order) VALUES (42, 'Contenido existente', 1)");
        }
        connection.createStatement().executeUpdate("INSERT INTO laboratory_analysis_sample_types SELECT 42, MIN(id) FROM sample_types");
        for (long id : new long[] {42, 99}) {
            connection.createStatement().executeUpdate("INSERT INTO analysis_views (analysis_id, analysis_name, visitor_id, viewed_at) VALUES ("
                    + id + ", 'Nombre histórico', '11111111-1111-4111-8111-111111111111', CURRENT_TIMESTAMP)");
            connection.createStatement().executeUpdate("INSERT INTO audit_logs (occurred_at, actor_email, actor_roles, action, resource, resource_id, analysis_id, credentials_changed, before_values) "
                    + "VALUES (CURRENT_TIMESTAMP, 'SYSTEM', '[]', 'UPDATE', 'laboratory-analyses', '" + id + "', " + id + ", FALSE, '{\"id\":" + id + "}')");
        }
        assertThat(flyway(false).migrate().migrationsExecuted).isEqualTo(3);
        UUID expected = db.migration.V9__laboratory_analysis_uuid.legacyId(42);
        try (var rows = connection.createStatement().executeQuery("SELECT archived_at FROM laboratory_analysis")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getObject(1)).isNull();
        }
        try (var rows = connection.createStatement().executeQuery("SELECT id, name FROM laboratory_analysis")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getObject(1, UUID.class)).isEqualTo(expected);
            assertThat(rows.getString(2)).isEqualTo("Prueba existente");
        }
        for (String table : new String[] {"laboratory_analysis_conditions", "laboratory_analysis_indications",
                "laboratory_analysis_interpretations", "laboratory_analysis_sample_types"}) {
            try (var rows = connection.createStatement().executeQuery("SELECT laboratory_analysis_id FROM " + table)) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getObject(1, UUID.class)).isEqualTo(expected);
                assertThat(rows.next()).isFalse();
            }
        }
        for (String table : new String[] {"analysis_views", "audit_logs"}) {
            try (var rows = connection.createStatement().executeQuery("SELECT analysis_id FROM " + table)) {
                var ids = new java.util.HashSet<UUID>();
                while (rows.next()) ids.add(rows.getObject(1, UUID.class));
                assertThat(ids).containsExactlyInAnyOrder(expected, db.migration.V9__laboratory_analysis_uuid.legacyId(99));
            }
        }
        try (var rows = connection.createStatement().executeQuery("SELECT resource_id, before_values FROM audit_logs WHERE analysis_id = '" + expected + "'")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getString(1)).isEqualTo(expected.toString());
            assertThat(rows.getString(2)).isEqualTo("{\"id\":42}");
        }
        assertThatThrownBy(() -> connection.createStatement().executeUpdate("INSERT INTO laboratory_analysis_conditions (laboratory_analysis_id, condition, display_order) VALUES ('"
                + UUID.randomUUID() + "', 'Sin padre', 1)")).isInstanceOf(java.sql.SQLException.class);
        assertThat(flyway(false).migrate().migrationsExecuted).isZero();
    }

    @Test
    void refusesToAdoptNonemptyDatabaseWithoutExplicitOptIn() throws Exception {
        script("V1__initial_schema.sql");
        assertThatThrownBy(() -> flyway(false).migrate()).isInstanceOf(FlywayException.class)
                .hasMessageContaining("non-empty");
    }

    @Test
    void detectsModifiedMigrationChecksums(@TempDir Path directory) throws Exception {
        flyway(false).migrate();
        for (String name : new String[] {"V1__initial_schema.sql", "V2__access_tokens.sql", "V3__laboratory_analysis_created_at.sql",
                "V4__seed_analysis_types.sql", "V5__sample_types.sql", "V6__seed_sample_types.sql",
                "V7__analysis_type_codes.sql", "V8__remove_laboratory_analysis_instructions.sql"}) {
            try (var input = new ClassPathResource("db/migration/" + name).getInputStream()) {
                Files.copy(input, directory.resolve(name));
            }
        }
        Files.writeString(directory.resolve("V3__laboratory_analysis_created_at.sql"), "SELECT 1;");
        Flyway modified = Flyway.configure().dataSource(url, user, "").defaultSchema(schema).schemas(schema)
                .locations("filesystem:" + directory.toAbsolutePath()).load();
        assertThat(modified.validateWithResult().validationSuccessful).isFalse();
    }
}
