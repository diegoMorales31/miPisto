package com.mipisto.controller.api;

import com.mipisto.dto.CategoryChangeDto;
import com.mipisto.dto.MonthSummaryDto;
import com.mipisto.dto.MonthTransactionsDto;
import com.mipisto.dto.SyncResultDto;
import com.mipisto.dto.UpdateCategoryRequest;
import com.mipisto.integration.PsuContext;
import com.mipisto.service.SyncReason;
import com.mipisto.service.TransactionService;
import com.mipisto.service.TransactionSyncService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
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

@RestController
@RequestMapping("/api")
public class TransactionApiController {

    private final TransactionService transactionService;
    private final TransactionSyncService transactionSyncService;
    private final Clock clock;

    public TransactionApiController(TransactionService transactionService,
                                    TransactionSyncService transactionSyncService, Clock clock) {
        this.transactionService = transactionService;
        this.transactionSyncService = transactionSyncService;
        this.clock = clock;
    }

    /** Transactions of a month ("2026-12"); the current month when omitted. */
    @GetMapping("/transactions")
    public MonthTransactionsDto transactions(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return transactionService.findByMonth(month != null ? month : YearMonth.now(clock));
    }

    @PutMapping("/transactions/{id}/category")
    public CategoryChangeDto updateCategory(@PathVariable Long id, @Valid @RequestBody UpdateCategoryRequest request) {
        return transactionService.updateCategory(id, request.categoryId());
    }

    @PostMapping("/transactions/category-changes/{undoId}/undo")
    public ResponseEntity<Void> undoCategoryChange(@PathVariable String undoId) {
        transactionService.undoCategoryChange(undoId);
        return ResponseEntity.noContent().build();
    }

    /** Chart data for the overview. */
    @GetMapping("/summary")
    public MonthSummaryDto summary(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return transactionService.summarize(month != null ? month : YearMonth.now(clock));
    }

    /**
     * Syncs as the signed-in user (user present). {@code ?reason=open} is the sync on opening the app, which
     * is skipped when the last sync is recent; without it, the Sync button.
     */
    @PostMapping("/sync")
    public SyncResultDto sync(@RequestParam(required = false) String reason, HttpServletRequest request) {
        SyncReason why = "open".equals(reason) ? SyncReason.ON_OPEN : SyncReason.MANUAL;
        return transactionSyncService.sync(why, PsuContext.from(request));
    }
}
