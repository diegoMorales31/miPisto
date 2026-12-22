package com.mipisto.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A plan with the figures the page shows.
 *
 * @param progress      whole percent saved, 0–100 (capped)
 * @param remaining     still to set apart, never negative
 * @param daysLeft      days until the due date (negative when overdue); null without a due date
 * @param monthlyNeeded what to set apart per month to make the due date; null when reached, overdue or no date
 * @param version       sent back when editing, to refuse an outdated form
 */
public record PlanDto(
        Long id,
        String name,
        BigDecimal targetAmount,
        BigDecimal savedAmount,
        LocalDate dueDate,
        int progress,
        BigDecimal remaining,
        Long daysLeft,
        BigDecimal monthlyNeeded,
        PlanStatus status,
        long version) {

    public enum PlanStatus { ACTIVE, OVERDUE, REACHED }
}
