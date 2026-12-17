package com.mipisto.exception;

/** A budget change that breaks a rule (e.g. a limit on Income); the message is shown as is. */
public class BudgetException extends RuntimeException {

    public BudgetException(String message) {
        super(message);
    }
}
