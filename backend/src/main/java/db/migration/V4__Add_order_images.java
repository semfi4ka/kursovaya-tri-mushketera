package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.io.IOException;
import java.io.InputStream;
import java.sql.PreparedStatement;

public class V4__Add_order_images extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        try (PreparedStatement update = context.getConnection()
                .prepareStatement("UPDATE orders SET image = ? WHERE id = ?")) {
            saveImage(update, 1, "order_art_cat_light.png");
            saveImage(update, 4, "translation_dictionary.png");
        }
    }

    private void saveImage(PreparedStatement update, long id, String filename) throws Exception {
        try (InputStream image = getClass().getResourceAsStream("/order-images/" + filename)) {
            if (image == null) throw new IOException("Missing order image: " + filename);
            update.setBytes(1, image.readAllBytes());
            update.setLong(2, id);
            update.executeUpdate();
        }
    }
}
