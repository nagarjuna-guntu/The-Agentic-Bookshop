package com.bookshop.catalog.outbox;

import lombok.extern.slf4j.Slf4j;
import org.springframework.resilience.InvocationRejectedException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class OutboxCleanupScheduler {
    private final OutboxCleanupService cleanupService;

    public OutboxCleanupScheduler(OutboxCleanupService cleanupService) {
        this.cleanupService = cleanupService;
    }

    @Scheduled(cron = "${app.outbox.cleanup.cron}")
    public void cleanup() {
        try {
            var _ = cleanupService.execute(SchedulePolicy.ENABLED_CLEANUP);
        } catch (InvocationRejectedException exception) {
            log.debug("Scheduled outbox cleanup skipped: another execution is already in progress");
        }
    }
}
