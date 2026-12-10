package com.myxpends.controller.api;

import com.myxpends.dto.MonthSummaryDto;
import com.myxpends.dto.MonthTransactionsDto;
import com.myxpends.dto.SyncResultDto;
import com.myxpends.dto.TransactionDto;
import com.myxpends.dto.UpdateCategoryRequest;
import com.myxpends.service.TransactionService;
import com.myxpends.service.TransactionSyncService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;

@RestController
@RequestMapping("/api")
public class TransactionApiController {

    /** How far back a manual sync looks. */
    static final int SYNC_DAYS = 90;

    private final TransactionService transactionService;
    private final TransactionSyncService transactionSyncService;

    public TransactionApiController(TransactionService transactionService,
                                    TransactionSyncService transactionSyncService) {
        this.transactionService = transactionService;
        this.transactionSyncService = transactionSyncService;
    }

    /** Transactions of a month ("2026-12"); the current month when omitted. */
    @GetMapping("/transactions")
    public MonthTransactionsDto transactions(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return transactionService.findByMonth(month != null ? month : YearMonth.now());
    }

    @PutMapping("/transactions/{id}/category")
    public TransactionDto updateCategory(@PathVariable Long id, @Valid @RequestBody UpdateCategoryRequest request) {
        return transactionService.updateCategory(id, request.categoryId());
    }

    /** Chart data for the overview. */
    @GetMapping("/summary")
    public MonthSummaryDto summary(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return transactionService.summarize(month != null ? month : YearMonth.now());
    }

    @PostMapping("/sync")
    public SyncResultDto sync() {
        LocalDate today = LocalDate.now();
        return new SyncResultDto(transactionSyncService.sync(today.minusDays(SYNC_DAYS), today));
    }
}
