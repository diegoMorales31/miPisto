package com.myxpends.controller;

import com.myxpends.exception.BankConnectionException;
import com.myxpends.service.BalanceService;
import com.myxpends.service.BankConnectionService;
import com.myxpends.service.TransactionSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

/** Bank status page and the Enable Banking login round trip. */
@Controller
@RequestMapping("/bank")
public class BankConnectionController {

    private static final Logger log = LoggerFactory.getLogger(BankConnectionController.class);
    private static final int FIRST_SYNC_DAYS = 90;
    private static final String NOT_CONFIGURED = "Enable Banking is not configured (see README).";

    /** Absent when enablebanking.app-id is not set. */
    private final ObjectProvider<BankConnectionService> bankConnectionService;
    private final TransactionSyncService transactionSyncService;
    private final BalanceService balanceService;

    public BankConnectionController(ObjectProvider<BankConnectionService> bankConnectionService,
                                    TransactionSyncService transactionSyncService,
                                    BalanceService balanceService) {
        this.bankConnectionService = bankConnectionService;
        this.transactionSyncService = transactionSyncService;
        this.balanceService = balanceService;
    }

    @GetMapping
    public String page(Model model) {
        BankConnectionService service = bankConnectionService.getIfAvailable();
        model.addAttribute("configured", service != null);
        if (service != null) {
            model.addAttribute("connections", service.findActive());
            try {
                model.addAttribute("banks", service.availableBanks());
            } catch (BankConnectionException e) {
                log.warn("Could not load bank list: {}", e.getMessage());
                model.addAttribute("banksError", e.getMessage());
            }
        }
        return "bank";
    }

    @PostMapping("/connect")
    public String connect(@RequestParam String bankName, RedirectAttributes redirect) {
        BankConnectionService service = bankConnectionService.getIfAvailable();
        if (service == null) {
            redirect.addFlashAttribute("error", NOT_CONFIGURED);
            return "redirect:/bank";
        }
        try {
            return "redirect:" + service.startConnection(bankName);
        } catch (BankConnectionException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/bank";
        }
    }

    /** The bank redirects here after the login (registered redirect URL). */
    @GetMapping("/callback")
    public String callback(@RequestParam(required = false) String code,
                           @RequestParam(required = false) String state,
                           @RequestParam(required = false) String error,
                           @RequestParam(name = "error_description", required = false) String errorDescription,
                           RedirectAttributes redirect) {
        BankConnectionService service = bankConnectionService.getIfAvailable();
        if (service == null) {
            redirect.addFlashAttribute("error", NOT_CONFIGURED);
            return "redirect:/bank";
        }
        try {
            int accounts = service.completeConnection(code, state, error, errorDescription);
            LocalDate today = LocalDate.now();
            int imported = transactionSyncService.sync(today.minusDays(FIRST_SYNC_DAYS), today);
            balanceService.refreshBalances();
            redirect.addFlashAttribute("message",
                    "Bank connected: " + accounts + " account(s) linked, " + imported + " new transaction(s) imported.");
        } catch (BankConnectionException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/bank";
    }
}
