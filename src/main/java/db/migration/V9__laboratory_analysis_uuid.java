package db.migration;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.UUID;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/** Converts existing IDs and every reference, including history for deleted analyses. */
public class V9__laboratory_analysis_uuid extends BaseJavaMigration {
    public static UUID legacyId(long id) {
        return UUID.nameUUIDFromBytes(("laboratory-analysis:" + id).getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        String[] detailTables = {"laboratory_analysis_conditions", "laboratory_analysis_indications",
                "laboratory_analysis_interpretations", "laboratory_analysis_sample_types"};
        String[] constraints = {"fk_condition_analysis", "fk_indication_analysis",
                "fk_interpretation_analysis", "fk_analysis_sample_analysis"};
        for (int index = 0; index < detailTables.length; index++) {
            execute(connection, "ALTER TABLE " + detailTables[index] + " DROP CONSTRAINT " + constraints[index]);
        }
        dropPrimaryKey(connection, "laboratory_analysis_sample_types");
        dropPrimaryKey(connection, "laboratory_analysis");
        execute(connection, "DROP INDEX idx_view_visitor");
        execute(connection, "DROP INDEX idx_view_analysis_time");
        execute(connection, "DROP INDEX idx_audit_analysis");

        convertColumn(connection, "laboratory_analysis", "id", true);
        for (String table : detailTables) {
            convertColumn(connection, table, "laboratory_analysis_id", table.equals("laboratory_analysis_sample_types"));
        }
        convertColumn(connection, "analysis_views", "analysis_id", true);
        convertColumn(connection, "audit_logs", "analysis_id", false);

        // Preserve original snapshots and request paths as historical evidence.
        // Only the searchable parent resource ID follows the converted primary key.
        try (var select = connection.prepareStatement("SELECT DISTINCT resource_id FROM audit_logs WHERE resource = 'laboratory-analyses'");
                var rows = select.executeQuery()) {
            var resourceIds = new ArrayList<String>();
            while (rows.next()) resourceIds.add(rows.getString(1));
            try (var update = connection.prepareStatement("UPDATE audit_logs SET resource_id = ? WHERE resource = 'laboratory-analyses' AND resource_id = ?")) {
                for (String id : resourceIds) {
                    update.setString(1, legacyId(Long.parseLong(id)).toString());
                    update.setString(2, id);
                    update.addBatch();
                }
                update.executeBatch();
            }
        }
        execute(connection, "ALTER TABLE laboratory_analysis ADD PRIMARY KEY (id)");
        execute(connection, "ALTER TABLE laboratory_analysis_sample_types ADD PRIMARY KEY (laboratory_analysis_id, sample_type_id)");
        for (int index = 0; index < detailTables.length; index++) {
            execute(connection, "ALTER TABLE " + detailTables[index] + " ADD CONSTRAINT " + constraints[index]
                    + " FOREIGN KEY (laboratory_analysis_id) REFERENCES laboratory_analysis(id)");
        }
        execute(connection, "CREATE INDEX idx_view_visitor ON analysis_views (analysis_id, visitor_id, viewed_at)");
        execute(connection, "CREATE INDEX idx_view_analysis_time ON analysis_views (analysis_id, viewed_at)");
        execute(connection, "CREATE INDEX idx_audit_analysis ON audit_logs (analysis_id, occurred_at)");
    }

    private void convertColumn(Connection connection, String table, String column, boolean required) throws SQLException {
        String replacement = column + "_uuid";
        execute(connection, "ALTER TABLE " + table + " ADD COLUMN " + replacement + " UUID");
        var ids = new ArrayList<Long>();
        try (var select = connection.createStatement();
                var rows = select.executeQuery("SELECT DISTINCT " + column + " FROM " + table + " WHERE " + column + " IS NOT NULL")) {
            while (rows.next()) ids.add(rows.getLong(1));
        }
        try (var update = connection.prepareStatement("UPDATE " + table + " SET " + replacement + " = ? WHERE " + column + " = ?")) {
            for (long id : ids) {
                update.setObject(1, legacyId(id));
                update.setLong(2, id);
                update.addBatch();
            }
            update.executeBatch();
        }
        execute(connection, "ALTER TABLE " + table + " DROP COLUMN " + column);
        execute(connection, "ALTER TABLE " + table + " RENAME COLUMN " + replacement + " TO " + column);
        if (required) execute(connection, "ALTER TABLE " + table + " ALTER COLUMN " + column + " SET NOT NULL");
    }

    private void dropPrimaryKey(Connection connection, String table) throws SQLException {
        String name;
        try (var select = connection.prepareStatement("SELECT constraint_name FROM information_schema.table_constraints "
                + "WHERE LOWER(table_schema) = LOWER(?) AND LOWER(table_name) = ? AND constraint_type = 'PRIMARY KEY'")) {
            select.setString(1, connection.getSchema());
            select.setString(2, table);
            try (var rows = select.executeQuery()) {
                if (!rows.next()) throw new SQLException("Missing primary key for " + table);
                name = rows.getString(1);
            }
        }
        execute(connection, "ALTER TABLE " + table + " DROP CONSTRAINT \"" + name.replace("\"", "\"\"") + "\"");
    }

    private void execute(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
