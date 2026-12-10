package com.myxpends.service;

import java.time.LocalDate;

public interface TransactionSyncService {

    /**
     * Pulls transactions from every {@link com.myxpends.integration.TransactionSource},
     * skips the ones already stored, categorizes and saves the rest, then refreshes account balances.
     *
     * @return number of new transactions stored
     */
    int sync(LocalDate from, LocalDate to);
}
