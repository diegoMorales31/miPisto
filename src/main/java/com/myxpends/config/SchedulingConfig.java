package com.myxpends.config;

import com.myxpends.service.BalanceService;
import com.myxpends.service.TransactionSyncService;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.LocalDate;

/** Daily automatic sync. Change the time with {@code myxpends.sync.cron}. */
@Configuration
@EnableScheduling
public class SchedulingConfig {

    private static final int DAILY_SYNC_DAYS = 10;

    private final TransactionSyncService transactionSyncService;
    private final BalanceService balanceService;

    public SchedulingConfig(TransactionSyncService transactionSyncService, BalanceService balanceService) {
        this.transactionSyncService = transactionSyncService;
        this.balanceService = balanceService;
    }

    @Scheduled(cron = "${myxpends.sync.cron:0 0 7 * * *}")
    public void dailySync() {
        LocalDate today = LocalDate.now();
        transactionSyncService.sync(today.minusDays(DAILY_SYNC_DAYS), today);
        balanceService.refreshBalances();
    }
}
