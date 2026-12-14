package com.mipisto.service;

import com.mipisto.dto.SyncResultDto;

public interface TransactionSyncService {

    /**
     * Pulls transactions from every {@link com.mipisto.integration.TransactionSource} for the window that
     * {@code reason} defines (ending today), skips the ones already stored, categorizes and saves the rest,
     * then refreshes account balances. Only one sync runs at a time; a second caller waits for the first.
     *
     * @return new transactions stored, and a readable line per bank that failed (never thrown, so one
     *         failing bank does not stop the others and the caller can show what went wrong)
     */
    SyncResultDto sync(SyncReason reason);
}
