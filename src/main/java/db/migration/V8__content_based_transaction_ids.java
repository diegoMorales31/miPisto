package db.migration;

import com.mipisto.integration.enablebanking.EnableBankingTransactionMapper;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bank transactions used to be keyed by the bank's reference, which for this bank is only "date.position"
 * (2026-12-14.0), or by a content fingerprint when no reference came. A movement first stored without a
 * reference and later sent with one was stored twice. This migration:
 * <ol>
 *   <li>deletes each fingerprint row that has a referenced twin with the same content (account, date,
 *       amount, description ignoring spacing and case), moving a manually chosen category to the twin;</li>
 *   <li>re-keys every positional or fingerprint row with {@link EnableBankingTransactionMapper#contentId},
 *       the ID the mapper now produces, numbering identical movements #1, #2… in id order.</li>
 * </ol>
 * Rows keyed by a real bank ID are left as they are. Lives in {@code db.migration}, where Flyway looks
 * for Java migrations.
 */
public class V8__content_based_transaction_ids extends BaseJavaMigration {

    private static final String SOURCE = "enablebanking";

    private record Row(long id, String externalId, String accountKey, LocalDate date, BigDecimal amount,
                       String description, Long categoryId, boolean manual) {
        boolean fingerprint() {
            return externalId.startsWith(accountKey + ":fp:");
        }
    }

    @Override
    public void migrate(Context context) throws SQLException {
        Connection db = context.getConnection();
        long before = count(db);

        Map<String, List<Row>> groups = new LinkedHashMap<>();
        for (Row row : rekeyableRows(db)) {
            String key = row.accountKey() + "\u0000" + EnableBankingTransactionMapper.contentId(
                    row.accountKey(), row.date(), row.amount(), row.description(), 1);
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }

        int deleted = 0;
        List<Row> kept = new ArrayList<>();
        for (List<Row> group : groups.values()) {
            List<Row> fingerprints = group.stream().filter(Row::fingerprint).toList();
            List<Row> referenced = group.stream().filter(r -> !r.fingerprint()).toList();
            int duplicates = Math.min(fingerprints.size(), referenced.size());
            for (int i = 0; i < duplicates; i++) {
                Row dup = fingerprints.get(i);
                Row twin = referenced.get(i);
                if (dup.manual() && !twin.manual()) {
                    moveManualCategory(db, dup.categoryId(), twin.id());
                }
                delete(db, dup.id());
                deleted++;
            }
            group.stream().filter(r -> !r.fingerprint() || fingerprints.indexOf(r) >= duplicates)
                    .forEach(kept::add);
        }

        // Two passes so a new ID never collides with another row's old one under the unique constraint.
        try (PreparedStatement tmp = db.prepareStatement("UPDATE transactions SET external_id = ? WHERE id = ?")) {
            for (Row row : kept) {
                tmp.setString(1, "v8-tmp:" + row.id());
                tmp.setLong(2, row.id());
                tmp.addBatch();
            }
            tmp.executeBatch();
        }
        Map<String, Integer> occurrences = new LinkedHashMap<>();
        try (PreparedStatement rekey = db.prepareStatement("UPDATE transactions SET external_id = ? WHERE id = ?")) {
            for (Row row : kept.stream().sorted((a, b) -> Long.compare(a.id(), b.id())).toList()) {
                String first = EnableBankingTransactionMapper.contentId(
                        row.accountKey(), row.date(), row.amount(), row.description(), 1);
                int occurrence = occurrences.merge(first, 1, Integer::sum);
                rekey.setString(1, EnableBankingTransactionMapper.contentId(
                        row.accountKey(), row.date(), row.amount(), row.description(), occurrence));
                rekey.setLong(2, row.id());
                rekey.addBatch();
            }
            rekey.executeBatch();
        }

        long after = count(db);
        if (after != before - deleted) {
            throw new IllegalStateException("V8: expected " + (before - deleted) + " bank transactions after "
                    + "removing " + deleted + " duplicates, found " + after);
        }
    }

    private static List<Row> rekeyableRows(Connection db) throws SQLException {
        List<Row> rows = new ArrayList<>();
        try (PreparedStatement select = db.prepareStatement("""
                SELECT id, external_id, booking_date, amount, description, category_id, category_manually_set
                FROM transactions WHERE source = ? ORDER BY id""")) {
            select.setString(1, SOURCE);
            try (ResultSet rs = select.executeQuery()) {
                while (rs.next()) {
                    String externalId = rs.getString("external_id");
                    if (!EnableBankingTransactionMapper.isContentOrPositionalId(externalId)) {
                        continue;
                    }
                    rows.add(new Row(rs.getLong("id"), externalId,
                            externalId.substring(0, externalId.indexOf(':')),
                            rs.getObject("booking_date", LocalDate.class), rs.getBigDecimal("amount"),
                            rs.getString("description"), rs.getObject("category_id", Long.class),
                            rs.getBoolean("category_manually_set")));
                }
            }
        }
        return rows;
    }

    private static void moveManualCategory(Connection db, Long categoryId, long toId) throws SQLException {
        try (PreparedStatement update = db.prepareStatement(
                "UPDATE transactions SET category_id = ?, category_manually_set = TRUE WHERE id = ?")) {
            update.setObject(1, categoryId);
            update.setLong(2, toId);
            update.executeUpdate();
        }
    }

    private static void delete(Connection db, long id) throws SQLException {
        try (PreparedStatement delete = db.prepareStatement("DELETE FROM transactions WHERE id = ?")) {
            delete.setLong(1, id);
            delete.executeUpdate();
        }
    }

    private static long count(Connection db) throws SQLException {
        try (Statement s = db.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM transactions WHERE source = '" + SOURCE + "'")) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
