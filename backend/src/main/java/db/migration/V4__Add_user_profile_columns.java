package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class V4__Add_user_profile_columns extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws SQLException {
        Connection connection = context.getConnection();
        Set<String> existing = new HashSet<>();
        try (ResultSet columns = connection.getMetaData().getColumns(connection.getCatalog(), null, "users", "%")) {
            while (columns.next()) existing.add(columns.getString("COLUMN_NAME"));
        }

        Map<String, String> profileColumns = Map.of(
                "about", "TEXT NULL",
                "client_notes", "TEXT NULL",
                "profile_photo", "MEDIUMBLOB NULL",
                "profile_photo_content_type", "VARCHAR(100) NULL"
        );
        List<String> additions = new ArrayList<>();
        profileColumns.forEach((column, type) -> {
            if (!existing.contains(column)) additions.add("ADD COLUMN " + column + " " + type);
        });
        if (additions.isEmpty()) return;

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("ALTER TABLE users " + String.join(", ", additions));
        }
    }
}
