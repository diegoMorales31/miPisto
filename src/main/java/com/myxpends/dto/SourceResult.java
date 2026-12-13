package com.myxpends.dto;

import java.util.List;

/**
 * What one transaction source returned: the transactions it could fetch, plus a readable line per
 * account or bank that failed (empty when everything worked).
 */
public record SourceResult(List<ImportedTransaction> transactions, List<String> problems) {

    public static SourceResult ok(List<ImportedTransaction> transactions) {
        return new SourceResult(transactions, List.of());
    }
}
