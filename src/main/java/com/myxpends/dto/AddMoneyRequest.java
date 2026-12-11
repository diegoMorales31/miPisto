package com.myxpends.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Money set apart for a plan: positive adds, negative takes out. */
public record AddMoneyRequest(
        @NotNull(message = "enter an amount")
        @Digits(integer = 13, fraction = 2, message = "use at most 2 decimals") BigDecimal amount) {
}
