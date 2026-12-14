package com.mipisto.service;

import com.mipisto.dto.BalanceSummaryDto;
import com.mipisto.integration.PsuContext;

public interface BalanceService {

    /**
     * Fetches the current balance of every account with a valid bank connection and stores it.
     * Failures are logged and leave the previous balance in place; this never throws.
     *
     * @param psu the user's browser when they started this, or null for a background read
     * @return number of accounts whose balance was updated
     */
    int refreshBalances(PsuContext psu);

    /** Stored balances, read from the database only (no bank call). */
    BalanceSummaryDto getSummary();
}
