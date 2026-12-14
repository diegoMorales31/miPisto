package com.mipisto.service;

/** Why a sync runs, which decides how far back it looks. The one place these windows are defined. */
public enum SyncReason {

    /** The Sync button. */
    MANUAL(90),
    /** The daily scheduled sync: recent days are enough, older ones were fetched before. */
    DAILY(10),
    /** Right after a bank login: fill in the last months. */
    AFTER_CONNECT(90);

    private final int days;

    SyncReason(int days) {
        this.days = days;
    }

    /** Days back from today, today included. */
    public int days() {
        return days;
    }
}
