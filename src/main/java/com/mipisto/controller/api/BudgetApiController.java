package com.mipisto.controller.api;

import com.mipisto.dto.BudgetAmountRequest;
import com.mipisto.dto.BudgetDto;
import com.mipisto.dto.FixedExpenseDto;
import com.mipisto.dto.FixedExpenseRequest;
import com.mipisto.service.BudgetService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.YearMonth;

/** "My budget": expected income, category limits and fixed expenses, checked against a month. */
@RestController
@RequestMapping("/api/budget")
public class BudgetApiController {

    private final BudgetService budgetService;
    private final Clock clock;

    public BudgetApiController(BudgetService budgetService, Clock clock) {
        this.budgetService = budgetService;
        this.clock = clock;
    }

    /** The budget against a month ("2026-12"); the current month when omitted. */
    @GetMapping
    public BudgetDto get(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return budgetService.forMonth(month != null ? month : YearMonth.now(clock));
    }

    /** {"amount": 1800} sets the expected monthly income; {"amount": null} clears it. */
    @PutMapping("/income")
    public ResponseEntity<Void> setIncome(@Valid @RequestBody BudgetAmountRequest request) {
        budgetService.setExpectedIncome(request.amount());
        return ResponseEntity.noContent().build();
    }

    /** {"amount": 250} sets the category's limit; {"amount": null} removes it. */
    @PutMapping("/categories/{categoryId}")
    public ResponseEntity<Void> setCategoryLimit(@PathVariable Long categoryId,
                                                 @Valid @RequestBody BudgetAmountRequest request) {
        budgetService.setCategoryLimit(categoryId, request.amount());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/fixed-expenses")
    public ResponseEntity<FixedExpenseDto> createFixedExpense(@Valid @RequestBody FixedExpenseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(budgetService.createFixedExpense(request));
    }

    @PutMapping("/fixed-expenses/{id}")
    public FixedExpenseDto updateFixedExpense(@PathVariable Long id, @Valid @RequestBody FixedExpenseRequest request) {
        return budgetService.updateFixedExpense(id, request);
    }

    @DeleteMapping("/fixed-expenses/{id}")
    public ResponseEntity<Void> deleteFixedExpense(@PathVariable Long id) {
        budgetService.deleteFixedExpense(id);
        return ResponseEntity.noContent().build();
    }
}
