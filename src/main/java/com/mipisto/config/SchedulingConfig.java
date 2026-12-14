package com.mipisto.config;

import com.mipisto.service.SyncReason;
import com.mipisto.service.TransactionSyncService;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Automatic background syncs, at 07:00 and 19:00 by default ({@code mipisto.sync.cron}). Each reads
 * transactions and balances of every account, so two a day stay within the four background reads per day
 * many banks allow; syncs the user starts are user-present and do not count.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {

    private final TransactionSyncService transactionSyncService;

    public SchedulingConfig(TransactionSyncService transactionSyncService) {
        this.transactionSyncService = transactionSyncService;
    }

    @Scheduled(cron = "${mipisto.sync.cron:0 0 7,19 * * *}")
    public void dailySync() {
        transactionSyncService.sync(SyncReason.DAILY);
    }
}
