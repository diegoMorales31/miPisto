package com.myxpends.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A transaction as delivered by a {@link com.myxpends.integration.TransactionSource}, before it is stored.
 *
 * @param externalId stable ID from the bank; the same movement must always get the same ID
 * @param amount     negative for money spent, positive for money received
 * @param merchant   counterparty name if the bank provides it, otherwise null
 */
public record ImportedTransaction(
        String externalId,
        LocalDate bookingDate,
        BigDecimal amount,
        String currency,
        String description,
        String merchant) {
}
