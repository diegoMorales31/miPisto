package com.mipisto.service;

import com.mipisto.dto.SyncResultDto;
import com.mipisto.integration.PsuContext;

public interface TransactionSyncService {

    /**
     * Pulls transactions from every {@link com.mipisto.integration.TransactionSource} for the window that
     * {@code reason} defines (ending today), skips the ones already stored, categorizes and saves the rest,
     * then refreshes account balances. Only one sync runs at a time; a second caller waits for the first,
     * except {@link SyncReason#ON_OPEN}, which is skipped when a sync is running or finished recently.
     *
     * @param psu the user's browser, used only when {@code reason} is user-present; null for background
     *
     * @return new transactions stored, and a readable line per bank that failed (never thrown, so one
     *         failing bank does not stop the others and the caller can show what went wrong)
     */
    SyncResultDto sync(SyncReason reason, PsuContext psu);

    /** A sync with no user present (background reads). */
    default SyncResultDto sync(SyncReason reason) {
        return sync(reason, null);
    }
}
