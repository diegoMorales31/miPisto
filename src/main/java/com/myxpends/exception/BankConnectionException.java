package com.myxpends.exception;

/** A bank connection step failed (Enable Banking error, cancelled login, invalid callback…). */
public class BankConnectionException extends RuntimeException {

    public BankConnectionException(String message) {
        super(message);
    }

    public BankConnectionException(String message, Throwable cause) {
        super(message, cause);
    }
}
