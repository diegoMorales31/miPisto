package com.mipisto.dto.enablebanking;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.time.LocalDate;
import java.util.List;

/** A transaction as returned by Enable Banking (only the fields MiPisto uses). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ApiTransaction(
        @JsonProperty("entry_reference") String entryReference,
        @JsonProperty("transaction_id") String transactionId,
        @JsonProperty("transaction_amount") Amount transactionAmount,
        /** "DBIT" = money out, "CRDT" = money in. */
        @JsonProperty("credit_debit_indicator") String creditDebitIndicator,
        /** "BOOK" = booked; others (PDNG, HOLD, …) are not final. */
        String status,
        @JsonProperty("booking_date") @JsonDeserialize(using = LenientDateDeserializer.class) LocalDate bookingDate,
        @JsonProperty("value_date") @JsonDeserialize(using = LenientDateDeserializer.class) LocalDate valueDate,
        @JsonProperty("transaction_date") @JsonDeserialize(using = LenientDateDeserializer.class) LocalDate transactionDate,
        Party creditor,
        Party debtor,
        @JsonProperty("remittance_information") List<String> remittanceInformation,
        @JsonProperty("merchant_category_code") String merchantCategoryCode,
        @JsonProperty("bank_transaction_code") BankTransactionCode bankTransactionCode) {

    /** Amount is a string in the API, e.g. "12.30"; the sign comes from creditDebitIndicator. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Amount(String amount, String currency) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Party(String name) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BankTransactionCode(String description, String code, @JsonProperty("sub_code") String subCode) {
    }
}
