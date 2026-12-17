package com.mipisto.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Create or edit a fixed expense. categoryId and dayOfMonth are optional. */
public record FixedExpenseRequest(
        @NotBlank(message = "give it a name") @Size(max = 100, message = "at most 100 characters") String name,
        @NotNull(message = "enter an amount") @DecimalMin(value = "0.01", message = "must be more than 0")
        @Digits(integer = 13, fraction = 2, message = "use at most 2 decimals") BigDecimal amount,
        Long categoryId,
        @Min(value = 1, message = "must be between 1 and 31") @Max(value = 31, message = "must be between 1 and 31")
        Short dayOfMonth) {
}
