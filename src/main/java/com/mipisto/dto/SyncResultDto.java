package com.mipisto.dto;

import java.util.List;

/**
 * Result of a sync.
 *
 * @param imported new transactions stored
 * @param problems one readable line per bank that failed, e.g. "Banco Santander: bank access has expired…";
 *                 empty when everything worked
 * @param skipped  true when nothing was asked from the bank because a sync ran moments ago (sync on opening)
 */
public record SyncResultDto(int imported, List<String> problems, boolean skipped) {

    public SyncResultDto(int imported, List<String> problems) {
        this(imported, problems, false);
    }

    public static SyncResultDto skippedResult() {
        return new SyncResultDto(0, List.of(), true);
    }
}
