package com.myxpends.exception;

/** A sign-up or password change that breaks a rule; the message is shown to the user as is. */
public class AccountException extends RuntimeException {

    public AccountException(String message) {
        super(message);
    }
}
