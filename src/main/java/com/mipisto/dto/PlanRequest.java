package com.mipisto.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Create or edit a plan. savedAmount may be omitted (0); dueDate is optional. version is the one the edit form was opened with. */
public record PlanRequest(
        @NotBlank(message = "give the plan a name") @Size(max = 100, message = "at most 100 characters") String name,
        @NotNull(message = "enter a target amount") @DecimalMin(value = "0.01", message = "must be more than 0")
        @Digits(integer = 13, fraction = 2, message = "use at most 2 decimals") BigDecimal targetAmount,
        @DecimalMin(value = "0", message = "cannot be negative")
        @Digits(integer = 13, fraction = 2, message = "use at most 2 decimals") BigDecimal savedAmount,
        LocalDate dueDate,
        Long version) {
}
