package com.myxpends.exception;

/** A plan change that breaks a rule (e.g. taking out more than was set apart); the message is shown as is. */
public class PlanException extends RuntimeException {

    public PlanException(String message) {
        super(message);
    }
}
