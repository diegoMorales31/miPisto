package com.myxpends.exception;

/** Enable Banking is not set up (no enablebanking.app-id). */
public class BankNotConfiguredException extends RuntimeException {

    public BankNotConfiguredException() {
        super("Enable Banking is not configured. Add your app ID and key path to config/application.yml (see README).");
    }
}
