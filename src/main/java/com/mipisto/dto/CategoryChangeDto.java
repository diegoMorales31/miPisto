package com.mipisto.dto;

/**
 * Result of changing a category by hand.
 *
 * @param alsoChanged how many other transactions moved because of it
 * @param ruleLearned false when only this transaction changes (a Bizum, a transfer, a text with no shop)
 * @param undoId      to undo it all; valid until the app restarts
 */
public record CategoryChangeDto(TransactionDto transaction, int alsoChanged, boolean ruleLearned, String undoId) {
}
