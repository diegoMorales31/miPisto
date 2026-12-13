package com.myxpends.integration;

import com.myxpends.dto.SourceResult;

import java.time.LocalDate;

/**
 * Somewhere transactions come from. Phase 2 adds an Enable Banking implementation;
 * every Spring bean implementing this interface is picked up by the sync automatically.
 */
public interface TransactionSource {

    /** Short unique name, stored with each transaction (e.g. "demo", "enablebanking"). */
    String name();

    /**
     * Transactions booked between {@code from} and {@code to}, both inclusive, plus a readable problem
     * line for each account that could not be read (so one failing bank never hides the others).
     */
    SourceResult fetchTransactions(LocalDate from, LocalDate to);
}
