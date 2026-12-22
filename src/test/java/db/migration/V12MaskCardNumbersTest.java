package db.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs V1–V11, stores a card payment as it used to be, then runs V12 on it. */
class V12MaskCardNumbersTest {

    @Test
    void hidesStoredCardNumbersAndChangesNothingElse() throws SQLException {
        String url = "jdbc:h2:mem:v12;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url, "sa", "").target("11").load().migrate();
        try (Connection db = DriverManager.getConnection(url, "sa", ""); Statement s = db.createStatement()) {
            s.executeUpdate("""
                    INSERT INTO transactions (id, source, external_id, booking_date, amount, currency, description, created_at) VALUES
                    (1, 'enablebanking', 'a:fp:1#1', '2026-12-01', -5, 'EUR', 'COMPRA ZARA, MADRID, TARJETA 4111111111111111 , COMISION 0,00', CURRENT_TIMESTAMP),
                    (2, 'enablebanking', 'a:fp:2#1', '2026-12-01', -5, 'EUR', 'RECIBO REF. MANDATO 1234567890123456', CURRENT_TIMESTAMP)""");

            Flyway.configure().dataSource(url, "sa", "").load().migrate();

            try (ResultSet rs = s.executeQuery("SELECT external_id, description FROM transactions ORDER BY id")) {
                rs.next();
                assertThat(rs.getString(1)).isEqualTo("a:fp:1#1");
                assertThat(rs.getString(2)).isEqualTo("COMPRA ZARA, MADRID, TARJETA ****1111 , COMISION 0,00");
                rs.next();
                assertThat(rs.getString(2)).isEqualTo("RECIBO REF. MANDATO 1234567890123456");
            }
        }
    }
}
