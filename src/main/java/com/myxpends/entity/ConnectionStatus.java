package com.myxpends.entity;

public enum ConnectionStatus {
    /** User was sent to the bank, callback not received yet. */
    PENDING,
    /** Bank access granted; transactions can be fetched until validUntil. */
    ACTIVE,
    /** User cancelled or the bank refused. */
    FAILED,
    /** A newer connection to the same bank took over. */
    REPLACED,
    /** The bank ended access before validUntil (expired or revoked session); the user must reconnect. */
    EXPIRED
}
