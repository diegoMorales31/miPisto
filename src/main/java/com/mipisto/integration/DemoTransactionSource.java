package com.mipisto.integration;

import com.mipisto.dto.ImportedTransaction;
import com.mipisto.dto.SourceResult;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * Fake but realistic monthly transactions, active only with the "demo" profile (opt-in).
 * IDs are deterministic, so syncing twice imports nothing new.
 */
@Component
@Profile("demo")
public class DemoTransactionSource implements TransactionSource {

    private record Template(int day, String description, String merchant, String amount) {
    }

    private static final List<Template> MONTH = List.of(
            new Template(1, "NOMINA EMPRESA DEMO SL", null, "2100.00"),
            new Template(1, "RECIBO ALQUILER PISO", null, "-850.00"),
            new Template(3, "COMPRA TARJ. 5402XXXX1234 MERCADONA VALENCIA", "MERCADONA", "-64.35"),
            new Template(5, "NETFLIX.COM", "NETFLIX", "-13.99"),
            new Template(5, "SPOTIFY AB", "SPOTIFY", "-11.99"),
            new Template(7, "RECIBO IBERDROLA CLIENTES", "IBERDROLA", "-58.20"),
            new Template(8, "GLOVO APP PEDIDO 88231", "GLOVO", "-23.50"),
            new Template(10, "CINESA PUERTO VENECIA", "CINESA", "-18.40"),
            new Template(12, "COMPRA TARJ. 5402XXXX1234 LIDL", "LIDL", "-41.10"),
            new Template(14, "UBER TRIP HELP.UBER.COM", "UBER", "-12.80"),
            new Template(15, "RECIBO MOVISTAR", "MOVISTAR", "-45.00"),
            new Template(18, "AMAZON EU SARL", "AMAZON", "-36.99"),
            new Template(20, "FARMACIA CENTRAL", null, "-9.75"),
            new Template(22, "BAR LA ESQUINA", null, "-16.00"),
            new Template(25, "REPSOL ESTACION 123", "REPSOL", "-55.00"),
            new Template(27, "COMPRA TARJ. 5402XXXX1234 MERCADONA VALENCIA", "MERCADONA", "-72.10"));

    private final Clock clock;

    public DemoTransactionSource(Clock clock) {
        this.clock = clock;
    }

    @Override
    public String name() {
        return "demo";
    }

    @Override
    public SourceResult fetchTransactions(LocalDate from, LocalDate to, PsuContext psu) {
        LocalDate today = LocalDate.now(clock);
        LocalDate end = to.isAfter(today) ? today : to;
        List<ImportedTransaction> result = new ArrayList<>();
        for (YearMonth ym = YearMonth.from(from); !ym.isAfter(YearMonth.from(end)); ym = ym.plusMonths(1)) {
            for (int i = 0; i < MONTH.size(); i++) {
                Template t = MONTH.get(i);
                LocalDate date = ym.atDay(Math.min(t.day(), ym.lengthOfMonth()));
                if (date.isBefore(from) || date.isAfter(end)) {
                    continue;
                }
                result.add(new ImportedTransaction(
                        "demo-" + ym + "-" + i, date, new BigDecimal(t.amount()), "EUR",
                        t.description(), t.merchant()));
            }
        }
        return SourceResult.ok(result);
    }
}
