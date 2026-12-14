package com.mipisto.exception;

import java.util.Set;

/** A bank connection step failed (Enable Banking error, cancelled login, invalid callback…). */
public class BankConnectionException extends RuntimeException {

    /** Enable Banking error codes meaning the bank session can no longer be used: the user must reconnect. */
    private static final Set<String> SESSION_GONE =
            Set.of("EXPIRED_SESSION", "REVOKED_SESSION", "SESSION_DOES_NOT_EXIST", "CLOSED_SESSION");

    /** Enable Banking's error code, e.g. "EXPIRED_SESSION"; null when there is none. */
    private final String errorCode;
    /** HTTP status Enable Banking answered with; null when no answer came (network error) or not an API call. */
    private final Integer httpStatus;

    public BankConnectionException(String message) {
        this(message, null, null, null);
    }

    public BankConnectionException(String message, Throwable cause) {
        this(message, null, null, cause);
    }

    public BankConnectionException(String message, String errorCode, Throwable cause) {
        this(message, errorCode, null, cause);
    }

    public BankConnectionException(String message, String errorCode, Integer httpStatus, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.httpStatus = httpStatus;
    }

    /** Enable Banking or the bank refused the request itself (HTTP 4xx), as opposed to being down. */
    public boolean isClientError() {
        return httpStatus != null && httpStatus >= 400 && httpStatus < 500;
    }

    public boolean isRateLimited() {
        return "ASPSP_RATE_LIMIT_EXCEEDED".equals(errorCode);
    }

    public String getErrorCode() {
        return errorCode;
    }

    /** True when the bank ended access (expired or revoked session): only reconnecting helps. */
    public boolean isSessionGone() {
        return errorCode != null && SESSION_GONE.contains(errorCode);
    }

    /** A short reason the user can act on, for sync messages. */
    public String userReason() {
        if (isSessionGone()) {
            return "bank access has expired. Reconnect your bank to keep syncing.";
        }
        if (isRateLimited()) {
            return "the bank's limit of updates for today was reached. Try again tomorrow.";
        }
        return "the bank could not be reached" + (errorCode != null ? " (" + errorCode + ")" : "") + ". Try again later.";
    }
}
