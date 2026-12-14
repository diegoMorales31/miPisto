package com.mipisto.service;

import com.mipisto.dto.PlanDto;
import com.mipisto.dto.PlanFundsDto;
import com.mipisto.dto.PlanRequest;

import java.math.BigDecimal;
import java.util.List;

public interface PlanService {

    /** Active plans by due date (soonest first), then those without a date, then reached ones. */
    List<PlanDto> findAll();

    PlanDto create(PlanRequest request);

    PlanDto update(Long id, PlanRequest request);

    /** Positive amount adds money set apart, negative takes some out (never below zero). */
    PlanDto addMoney(Long id, BigDecimal amount);

    void delete(Long id);

    /** Bank balance (EUR), total set apart in plans, and what is left free. */
    PlanFundsDto funds();
}
