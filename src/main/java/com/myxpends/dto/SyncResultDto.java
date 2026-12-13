package com.myxpends.dto;

import java.util.List;

/**
 * Result of a sync.
 *
 * @param imported new transactions stored
 * @param problems one readable line per bank that failed, e.g. "Banco Santander: bank access has expired…";
 *                 empty when everything worked
 */
public record SyncResultDto(int imported, List<String> problems) {
}
