package com.mipisto.integration.enablebanking;

import com.mipisto.dto.ImportedTransaction;
import com.mipisto.dto.enablebanking.ApiTransaction;
import com.mipisto.dto.enablebanking.ApiTransaction.Amount;
import com.mipisto.dto.enablebanking.ApiTransaction.Party;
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

    private static ApiTransaction withIds(String entryReference, String transactionId, String amount,
                                          String indicator, String description) {
        return new ApiTransaction(entryReference, transactionId, new Amount(amount, "EUR"), indicator, "BOOK", DAY,
                null, null, null, null, List.of(description), null, null);
    }

    private static String id(ApiTransaction t) {
        return EnableBankingTransactionMapper.map("acc", List.of(t)).getFirst().externalId();
    }

    @Test
    void aPositionalReferenceIsIgnoredSoAMovementKeepsItsIdWhenTheBankAddsOneLater() {
        // 13 Dec: sent without a reference. 17 Dec: sent again with "2026-12-14.0" and re-spaced text.
        String before = id(withIds(null, null, "460.00", "CRDT", "INGRESO EN CAJERO AUTOMATICO"));
        String after = id(withIds("2026-12-14.0", null, "460.00", "CRDT", "INGRESO  EN CAJERO AUTOMATICO"));

        assertThat(after).isEqualTo(before).contains(":fp:");
    }

    @Test
    void aMovementKeepsItsIdWhenTheBankShiftsItsPositionInTheDay() {
        var coffee = withIds("2026-11-03.0", null, "1.50", "DBIT", "CAFE PLAZA");
        var coffeeShifted = withIds("2026-11-03.1", null, "1.50", "DBIT", "CAFE PLAZA");
        var bread = withIds("2026-11-03.0", null, "2.00", "DBIT", "PANADERIA");

        String first = EnableBankingTransactionMapper.map("acc", List.of(coffee)).getFirst().externalId();
        var later = EnableBankingTransactionMapper.map("acc", List.of(bread, coffeeShifted));

        assertThat(later.get(1).externalId()).isEqualTo(first);
        assertThat(later.get(0).externalId()).isNotEqualTo(first);
    }

    @Test
    void spacingAndCaseOfTheDescriptionDoNotChangeTheIdButTheTextIsStoredAsSent() {
        var plain = withIds(null, null, "6.10", "DBIT", "Pago movil EN EL CRUCE");
        var spaced = withIds(null, null, "6.10", "DBIT", "  PAGO  MOVIL en el   CRUCE ");

        assertThat(id(spaced)).isEqualTo(id(plain));
        assertThat(EnableBankingTransactionMapper.map("acc", List.of(spaced)).getFirst().description())
                .isEqualTo("PAGO  MOVIL en el   CRUCE");
    }

    @Test
    void theAmountsScaleDoesNotChangeTheId() {
        assertThat(id(withIds(null, null, "460", "CRDT", "INGRESO")))
                .isEqualTo(id(withIds(null, null, "460.00", "CRDT", "INGRESO")));
    }

    @Test
    void aRealBankIdIsUsedPreferringTheTransactionId() {
        assertThat(id(withIds("2026-11-03.0", "TX-9F2A", "1.00", "DBIT", "X"))).isEqualTo("acc:TX-9F2A");
        assertThat(id(withIds("REF-77", null, "1.00", "DBIT", "X"))).isEqualTo("acc:REF-77");
        assertThat(id(withIds("REF-77", "TX-9F2A", "1.00", "DBIT", "X"))).isEqualTo("acc:TX-9F2A");
    }

    @Test
    void storedIdsThatArePositionalOrContentBasedAreRecognisedAndRealOnesAreNot() {
        assertThat(EnableBankingTransactionMapper.isContentOrPositionalId("acc:2026-12-14.2")).isTrue();
        assertThat(EnableBankingTransactionMapper.isContentOrPositionalId("acc:fp:abc#1")).isTrue();
        assertThat(EnableBankingTransactionMapper.isContentOrPositionalId("acc:TX-9F2A")).isFalse();
        assertThat(EnableBankingTransactionMapper.isContentOrPositionalId("demo-17")).isFalse();
    }
}
