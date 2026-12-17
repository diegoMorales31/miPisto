package com.mipisto.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;

import java.math.BigDecimal;

/** Expected income or a category limit; null clears it. */
public record BudgetAmountRequest(
        @DecimalMin(value = "0", message = "cannot be negative")
        @Digits(integer = 13, fraction = 2, message = "use at most 2 decimals") BigDecimal amount) {
}
