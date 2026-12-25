package db.migration;

import com.mipisto.dto.enablebanking.ApiTransaction;
import com.mipisto.integration.enablebanking.EnableBankingTransactionMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs V1–V7, stores the 17 Dec situation, then runs V8 on it. */
class V8ContentBasedTransactionIdsTest {

    private static final String ACC = "QF5llOTZ.acc=";
    private static final LocalDate DEC_14 = LocalDate.of(2026, 12, 14);

    private String url;
    private Flyway flyway;

    @BeforeEach
    void migrateToV7() {
        url = "jdbc:h2:mem:v8-" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        flyway = Flyway.configure().dataSource(url, "sa", "").target("7").load();
        flyway.migrate();
    }

    @Test
    void removesTheDuplicatesKeepsTwinChargesAndRekeysEverything() throws SQLException {
        try (Connection db = DriverManager.getConnection(url, "sa", "")) {
            long category = insertCategory(db, "Bizum");
            // Stored on 13 Dec without a reference; the user then categorised the transfer by hand.
            insert(db, 118, ACC + ":fp:5fdbdaaab29e67bec0a5392f97582621#1", DEC_14, "460.00",
                    "INGRESO EN CAJERO AUTOMATICO", null, false);
            insert(db, 119, ACC + ":fp:94878f548094f05f7301b2b2ecddbcb4#1", DEC_14, "-100.00",
                    "TRANSFERENCIA A FAVOR DE LUCIA", category, true);
            // The same three on 17 Dec, now with positional references.
            insert(db, 125, ACC + ":2026-12-14.0", DEC_14, "460.00", "INGRESO  EN CAJERO AUTOMATICO", null, false);
            insert(db, 126, ACC + ":2026-12-14.1", DEC_14, "-100.00", "TRANSFERENCIA A FAVOR DE LUCIA", null, false);
            // Two real, identical charges on another day: both stay.
            insert(db, 109, ACC + ":2026-09-18.0", LocalDate.of(2026, 9, 18), "-17.00", "PELUQUERIA", null, false);
            insert(db, 111, ACC + ":2026-09-18.1", LocalDate.of(2026, 9, 18), "-17.00", "PELUQUERIA", null, false);
            // A real bank ID and another source are not touched.
            insert(db, 200, ACC + ":TX-9F2A", DEC_14, "-3.00", "KIOSKO", null, false);
            insertDemo(db, 300, "demo-2026-12-1");
        }

        flyway = Flyway.configure().dataSource(url, "sa", "").load();
        flyway.migrate();

        Map<Long, String> ids = externalIds();
        assertThat(ids).containsOnlyKeys(109L, 111L, 125L, 126L, 200L, 300L);
        assertThat(ids.get(125L)).isEqualTo(EnableBankingTransactionMapper.contentId(
                ACC, DEC_14, new BigDecimal("460.00"), "INGRESO EN CAJERO AUTOMATICO", 1));
        assertThat(ids.get(126L)).endsWith("#1");
        assertThat(ids.get(109L)).endsWith("#1");
        assertThat(ids.get(111L)).endsWith("#2").startsWith(ids.get(109L).replace("#1", ""));
        assertThat(ids.get(200L)).isEqualTo(ACC + ":TX-9F2A");
        assertThat(ids.get(300L)).isEqualTo("demo-2026-12-1");

        try (Connection db = DriverManager.getConnection(url, "sa", "");
             Statement s = db.createStatement();
             ResultSet rs = s.executeQuery(
                     "SELECT category_id IS NOT NULL, category_manually_set FROM transactions WHERE id = 126")) {
            rs.next();
            assertThat(rs.getBoolean(1)).as("manual category moved to the kept twin").isTrue();
            assertThat(rs.getBoolean(2)).isTrue();
        }
    }

    @Test
    void theNextSyncFindsTheMigratedTransactionsAlreadyStored() throws SQLException {
        try (Connection db = DriverManager.getConnection(url, "sa", "")) {
            insert(db, 1, ACC + ":2026-12-14.0", DEC_14, "-6.10", "PAGO MOVIL EN EL CRUCE", null, false);
        }
        Flyway.configure().dataSource(url, "sa", "").load().migrate();

        // The bank now lists it in another position of the day.
        var fromBank = EnableBankingTransactionMapper.map(ACC, List.of(new ApiTransaction("2026-12-14.3", null,
                new ApiTransaction.Amount("6.10", "EUR"), "DBIT", "BOOK", DEC_14, null, null, null, null,
                List.of("PAGO MOVIL EN EL CRUCE"), null, null))).transactions();

        assertThat(externalIds().get(1L)).isEqualTo(fromBank.getFirst().externalId());
    }

    private Map<Long, String> externalIds() throws SQLException {
        Map<Long, String> ids = new LinkedHashMap<>();
        try (Connection db = DriverManager.getConnection(url, "sa", "");
             Statement s = db.createStatement();
             ResultSet rs = s.executeQuery("SELECT id, external_id FROM transactions ORDER BY id")) {
            while (rs.next()) {
                ids.put(rs.getLong(1), rs.getString(2));
            }
        }
        return ids;
    }

    private static long insertCategory(Connection db, String name) throws SQLException {
        try (Statement s = db.createStatement()) {
            s.executeUpdate("INSERT INTO category (name, color) VALUES ('" + name + "', '#000000')");
            try (ResultSet rs = s.executeQuery("SELECT id FROM category WHERE name = '" + name + "'")) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static void insert(Connection db, long id, String externalId, LocalDate date, String amount,
                               String description, Long categoryId, boolean manual) throws SQLException {
        insert(db, id, "enablebanking", externalId, date, amount, description, categoryId, manual);
    }

    private static void insertDemo(Connection db, long id, String externalId) throws SQLException {
        insert(db, id, "demo", externalId, DEC_14, "-1.00", "DEMO", null, false);
    }

    private static void insert(Connection db, long id, String source, String externalId, LocalDate date,
                               String amount, String description, Long categoryId, boolean manual)
            throws SQLException {
        try (var ps = db.prepareStatement("""
                INSERT INTO transactions (id, source, external_id, booking_date, amount, currency, description,
                                          category_id, category_manually_set, created_at)
                VALUES (?, ?, ?, ?, ?, 'EUR', ?, ?, ?, CURRENT_TIMESTAMP)""")) {
            ps.setLong(1, id);
            ps.setString(2, source);
            ps.setString(3, externalId);
            ps.setObject(4, date);
            ps.setBigDecimal(5, new BigDecimal(amount));
            ps.setString(6, description);
            ps.setObject(7, categoryId);
            ps.setBoolean(8, manual);
            ps.executeUpdate();
        }
    }
}
