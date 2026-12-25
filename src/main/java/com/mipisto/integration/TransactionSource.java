package com.mipisto.integration;

import com.mipisto.dto.SourceResult;

import java.time.LocalDate;

/**
 * Somewhere transactions come from (the bank through Enable Banking, or demo data);
 * every Spring bean implementing this interface is picked up by the sync automatically.
 */
public interface TransactionSource {

    /** Short unique name, stored with each transaction (e.g. "demo", "enablebanking"). */
    String name();

    /**
     * Transactions booked between {@code from} and {@code to}, both inclusive (a source may start earlier to
     * fill a gap since its last sync), plus a readable problem
     * line for each account that could not be read (so one failing bank never hides the others).
     *
     * @param psu the user's browser when they started this sync, or null for a background read
     */
    SourceResult fetchTransactions(LocalDate from, LocalDate to, PsuContext psu);

    /**
     * Called once a batch from {@link #fetchTransactions} is stored, in the same database transaction, so the
     * source can remember that the account was read up to {@code to}.
     */
    default void stored(SourceResult.Batch batch, LocalDate to) {
    }
}
