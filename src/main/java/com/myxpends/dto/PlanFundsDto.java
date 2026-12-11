package com.myxpends.dto;

import java.math.BigDecimal;

/**
 * Money set apart in plans against the bank balance (EUR).
 *
 * @param balance  bank balance in EUR from the last sync; null when no bank balance is known
 * @param setApart total set apart across all plans
 * @param free     balance minus set apart (negative when more is set apart than is in the account);
 *                 null when the balance is unknown
 */
public record PlanFundsDto(BigDecimal balance, BigDecimal setApart, BigDecimal free) {
}
