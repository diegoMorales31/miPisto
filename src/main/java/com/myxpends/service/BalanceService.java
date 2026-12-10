package com.myxpends.service;

import com.myxpends.dto.BalanceSummaryDto;

public interface BalanceService {

    /**
     * Fetches the current balance of every account with a valid bank connection and stores it.
     * Failures are logged and leave the previous balance in place; this never throws.
     *
     * @return number of accounts whose balance was updated
     */
    int refreshBalances();

    /** Stored balances, read from the database only (no bank call). */
    BalanceSummaryDto getSummary();
}
