package com.myxpends.integration;

import com.myxpends.dto.ImportedTransaction;

import java.time.LocalDate;
import java.util.List;

/**
 * Somewhere transactions come from. Phase 2 adds an Enable Banking implementation;
 * every Spring bean implementing this interface is picked up by the sync automatically.
 */
public interface TransactionSource {

    /** Short unique name, stored with each transaction (e.g. "demo", "enablebanking"). */
    String name();

    /** Transactions booked between {@code from} and {@code to}, both inclusive. */
    List<ImportedTransaction> fetchTransactions(LocalDate from, LocalDate to);
}
