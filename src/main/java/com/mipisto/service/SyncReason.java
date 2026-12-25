package com.mipisto.service;

/**
 * Why a sync runs, which decides how far back it looks at least and whether the user is present. A source
 * goes back further by itself when an account was last read before that.
 *
 * <p>User present means the user started the sync from their browser: the bank reads carry PSU headers and
 * do not count against the few background reads per day banks allow under PSD2. Background syncs must not
 * send them (Enable Banking's rule).
 */
public enum SyncReason {

    /** The Sync button. */
    MANUAL(90, true),
    /** Opening the app (or coming back to it): skipped when the last sync is recent. */
    ON_OPEN(10, true),
    /** The scheduled sync: recent days are enough, older ones were fetched before. */
    DAILY(10, false),
    /** Right after a bank login: fill in the last months. */
    AFTER_CONNECT(90, true);

    private final int days;
    private final boolean userPresent;

    SyncReason(int days, boolean userPresent) {
        this.days = days;
        this.userPresent = userPresent;
    }

    /** Days back from today, today included. */
    public int days() {
        return days;
    }

    /** Whether the user's browser details may be sent to the bank with this sync. */
    public boolean userPresent() {
        return userPresent;
    }
}
