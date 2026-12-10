package com.myxpends.integration.enablebanking;

import com.myxpends.dto.ImportedTransaction;
import com.myxpends.dto.enablebanking.ApiTransaction;
import com.myxpends.dto.enablebanking.ApiTransaction.Amount;
import com.myxpends.dto.enablebanking.ApiTransaction.Party;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EnableBankingTransactionMapperTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 3);

    private static ApiTransaction tx(String ref, String amount, String indicator, String status,
                                     Party creditor, Party debtor, List<String> remittance) {
        return new ApiTransaction(ref, null, new Amount(amount, "EUR"), indicator, status, DAY, null, null,
                creditor, debtor, remittance, null, null);
    }

    @Test
    void debitIsNegativeWithCreditorAsMerchant() {
        var result = EnableBankingTransactionMapper.map("acc",
                List.of(tx("r1", "64.35", "DBIT", "BOOK", new Party("MERCADONA"), new Party("ME"), List.of("COMPRA", "MERCADONA VALENCIA"))));

        ImportedTransaction t = result.getFirst();
        assertThat(t.amount()).isEqualByComparingTo("-64.35");
        assertThat(t.merchant()).isEqualTo("MERCADONA");
        assertThat(t.description()).isEqualTo("COMPRA MERCADONA VALENCIA");
        assertThat(t.externalId()).isEqualTo("acc:r1");
        assertThat(t.bookingDate()).isEqualTo(DAY);
    }

    @Test
    void creditIsPositiveWithDebtorAsMerchant() {
        var result = EnableBankingTransactionMapper.map("acc",
                List.of(tx("r2", "2100.00", "CRDT", "BOOK", new Party("ME"), new Party("EMPRESA SL"), null)));

        assertThat(result.getFirst().amount()).isEqualByComparingTo("2100.00");
        assertThat(result.getFirst().merchant()).isEqualTo("EMPRESA SL");
        assertThat(result.getFirst().description()).isEqualTo("EMPRESA SL");
    }

    @Test
    void skipsTransactionsThatAreNotBooked() {
        var result = EnableBankingTransactionMapper.map("acc", List.of(
                tx("p", "1.00", "DBIT", "PDNG", null, null, List.of("PENDING")),
                tx("b", "1.00", "DBIT", "BOOK", null, null, List.of("BOOKED"))));

        assertThat(result).extracting(ImportedTransaction::description).containsExactly("BOOKED");
    }

    @Test
    void withoutBankReferenceIdsAreStableAndIdenticalMovementsStayDistinct() {
        var coffee = tx(null, "1.50", "DBIT", "BOOK", new Party("CAFE"), null, List.of("CAFE PLAZA"));

        var first = EnableBankingTransactionMapper.map("acc", List.of(coffee, coffee));
        var again = EnableBankingTransactionMapper.map("acc", List.of(coffee, coffee));

        assertThat(first).extracting(ImportedTransaction::externalId).doesNotHaveDuplicates();
        assertThat(first.get(0).externalId()).endsWith("#1");
        assertThat(first.get(1).externalId()).endsWith("#2");
        assertThat(again).extracting(ImportedTransaction::externalId)
                .containsExactlyElementsOf(first.stream().map(ImportedTransaction::externalId).toList());
    }
}
