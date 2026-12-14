package com.mipisto.config;

import com.mipisto.service.SyncReason;
import com.mipisto.service.TransactionSyncService;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Daily automatic sync. Change the time with {@code mipisto.sync.cron}. */
@Configuration
@EnableScheduling
public class SchedulingConfig {

    private final TransactionSyncService transactionSyncService;

    public SchedulingConfig(TransactionSyncService transactionSyncService) {
        this.transactionSyncService = transactionSyncService;
    }

    @Scheduled(cron = "${mipisto.sync.cron:0 0 7 * * *}")
    public void dailySync() {
        transactionSyncService.sync(SyncReason.DAILY);
    }
}
