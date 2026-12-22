package db.migration;

import com.mipisto.integration.enablebanking.CardNumbers;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Hides the card numbers in stored descriptions, as the import now does for new ones. IDs are not touched:
 * they come from the bank's original text, so the next sync still recognises these transactions.
 */
public class V12__mask_card_numbers extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws SQLException {
        try (Statement select = context.getConnection().createStatement();
             PreparedStatement update = context.getConnection()
                     .prepareStatement("UPDATE transactions SET description = ? WHERE id = ?");
             ResultSet rs = select.executeQuery("SELECT id, description FROM transactions")) {
            while (rs.next()) {
                String masked = CardNumbers.mask(rs.getString("description"));
                if (!masked.equals(rs.getString("description"))) {
                    update.setString(1, masked);
                    update.setLong(2, rs.getLong("id"));
                    update.addBatch();
                }
            }
            update.executeBatch();
        }
    }
}
