package com.myxpends.service;

import com.myxpends.dto.SyncResultDto;

import java.time.LocalDate;

public interface TransactionSyncService {

    /**
     * Pulls transactions from every {@link com.myxpends.integration.TransactionSource},
     * skips the ones already stored, categorizes and saves the rest, then refreshes account balances.
     *
     * @return new transactions stored, and a readable line per bank that failed (never thrown, so one
     *         failing bank does not stop the others and the caller can show what went wrong)
     */
    SyncResultDto sync(LocalDate from, LocalDate to);
}
