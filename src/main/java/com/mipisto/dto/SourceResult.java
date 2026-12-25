package com.mipisto.dto;

import java.util.List;

/**
 * What one transaction source returned: a batch per account it could read, plus a readable line per
 * account or bank that failed (empty when everything worked).
 */
public record SourceResult(List<Batch> batches, List<String> problems) {

    /**
     * The transactions of one account, stored together.
     *
     * @param accountId the {@link com.mipisto.entity.BankAccount}; null when the source has no accounts
     * @param label     how to name the account's bank in messages; null to use the source's name
     */
    public record Batch(Long accountId, String label, List<ImportedTransaction> transactions) {
    }

    public static SourceResult ok(List<ImportedTransaction> transactions) {
        return new SourceResult(List.of(new Batch(null, null, transactions)), List.of());
    }

    /** "1 transaction could not be read and was skipped." */
    public static String skippedMessage(int count) {
        return count == 1 ? "1 transaction could not be read and was skipped."
                : count + " transactions could not be read and were skipped.";
    }
}
