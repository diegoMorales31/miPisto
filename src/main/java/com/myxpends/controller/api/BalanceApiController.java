package com.myxpends.controller.api;

import com.myxpends.dto.BalanceSummaryDto;
import com.myxpends.service.BalanceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/balance")
public class BalanceApiController {

    private final BalanceService balanceService;

    public BalanceApiController(BalanceService balanceService) {
        this.balanceService = balanceService;
    }

    /** Stored balances; refreshed by sync, never fetched from the bank here. */
    @GetMapping
    public BalanceSummaryDto balance() {
        return balanceService.getSummary();
    }
}
