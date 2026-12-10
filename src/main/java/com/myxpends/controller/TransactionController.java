package com.myxpends.controller;

import com.myxpends.dto.UpdateCategoryRequest;
import com.myxpends.service.BalanceService;
import com.myxpends.service.CategoryService;
import com.myxpends.service.TransactionService;
import com.myxpends.service.TransactionSyncService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.YearMonth;

@Controller
public class TransactionController {

    /** How far back "Sync" looks. */
    private static final int SYNC_DAYS = 90;

    private final TransactionService transactionService;
    private final TransactionSyncService transactionSyncService;
    private final CategoryService categoryService;
    private final BalanceService balanceService;

    public TransactionController(TransactionService transactionService,
                                 TransactionSyncService transactionSyncService,
                                 CategoryService categoryService,
                                 BalanceService balanceService) {
        this.transactionService = transactionService;
        this.transactionSyncService = transactionSyncService;
        this.categoryService = categoryService;
        this.balanceService = balanceService;
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/transactions";
    }

    @GetMapping("/transactions")
    public String list(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                       Model model) {
        YearMonth selected = month != null ? month : YearMonth.now();
        model.addAttribute("data", transactionService.findByMonth(selected));
        model.addAttribute("categories", categoryService.findAll());
        model.addAttribute("balance", balanceService.getSummary());
        model.addAttribute("previousMonth", selected.minusMonths(1));
        model.addAttribute("nextMonth", selected.plusMonths(1));
        return "transactions";
    }

    @PostMapping("/transactions/{id}/category")
    public String updateCategory(@PathVariable Long id,
                                 @Valid @ModelAttribute UpdateCategoryRequest request,
                                 @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        transactionService.updateCategory(id, request.categoryId());
        return "redirect:/transactions?month=" + month;
    }

    @PostMapping("/transactions/sync")
    public String sync(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                       RedirectAttributes redirect) {
        LocalDate today = LocalDate.now();
        int imported = transactionSyncService.sync(today.minusDays(SYNC_DAYS), today);
        balanceService.refreshBalances();
        redirect.addFlashAttribute("message", imported + " new transaction(s) imported");
        return "redirect:/transactions?month=" + month;
    }
}
