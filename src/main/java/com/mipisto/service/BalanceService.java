package com.mipisto.service;

import com.mipisto.dto.BalanceSummaryDto;
import com.mipisto.integration.PsuContext;

import java.util.List;

public interface BalanceService {

    /**
     * Fetches the current balance of every account with a valid bank connection and stores it.
     * Failures leave the previous balance in place.
     *
     * @param psu the user's browser when they started this, or null for a background read
     * @return a readable line per bank whose balance could not be updated; empty when everything worked
     */
    List<String> refreshBalances(PsuContext psu);

    /** Stored balances, read from the database only (no bank call). */
    BalanceSummaryDto getSummary();
}
