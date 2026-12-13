package com.myxpends.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Stored balances of all linked accounts.
 *
 * @param totals    sum per currency (normally just EUR); empty when no balance is known yet
 * @param accounts  one row per account with a known balance
 * @param updatedAt     oldest refresh time among the accounts, so the page never overstates freshness
 * @param accessExpired true when the bank ended access for an account: its balance is the last one known
 */
public record BalanceSummaryDto(Map<String, BigDecimal> totals, List<AccountBalance> accounts, Instant updatedAt,
                                boolean accessExpired) {

    public record AccountBalance(String name, String ibanMasked, BigDecimal amount, String currency) {
    }

    public boolean isEmpty() {
        return accounts.isEmpty();
    }
}
