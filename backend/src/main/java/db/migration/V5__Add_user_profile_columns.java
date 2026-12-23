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
import java.util.Set;

public class V5__Add_user_profile_columns extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws SQLException {
        Connection connection = context.getConnection();
        Set<String> existing = new HashSet<>();
        try (ResultSet columns = connection.getMetaData().getColumns(connection.getCatalog(), null, "users", "%")) {
            while (columns.next()) existing.add(columns.getString("COLUMN_NAME"));
        }

        List<String> additions = new ArrayList<>();
        if (!existing.contains("about")) additions.add("ADD COLUMN about TEXT NULL");
        if (!existing.contains("client_notes")) additions.add("ADD COLUMN client_notes TEXT NULL");
        if (!existing.contains("profile_photo")) additions.add("ADD COLUMN profile_photo MEDIUMBLOB NULL");
        if (!existing.contains("profile_photo_content_type")) {
            additions.add("ADD COLUMN profile_photo_content_type VARCHAR(100) NULL");
        }
        if (additions.isEmpty()) return;

        StringBuilder sql = new StringBuilder("ALTER TABLE users ");
        for (int i = 0; i < additions.size(); i++) {
            if (i > 0) sql.append(", ");
            sql.append(additions.get(i));
        }
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql.toString());
        }
    }
}
