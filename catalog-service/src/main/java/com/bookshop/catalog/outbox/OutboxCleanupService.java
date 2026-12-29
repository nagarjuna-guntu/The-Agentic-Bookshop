package com.bookshop.catalog.outbox;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import static com.bookshop.catalog.outbox.SkipReason.DEBEZIUM_CONNECTOR_NOT_RUNNING;
import static com.bookshop.catalog.outbox.SkipReason.DISABLED_BY_CONFIG;

@Service
@Slf4j
public class OutboxCleanupService {
    private final OutboxCleanupRepository cleanupRepository;
    private final DebeziumStatusChecker statusChecker;
    private final OutboxCleanupProperties cleanupProperties;
    private final Counter deleteCounter;
    private final Clock clock;


    public OutboxCleanupService(OutboxCleanupRepository cleanupRepository, DebeziumStatusChecker statusChecker,
                                OutboxCleanupProperties cleanupProperties,
                                MeterRegistry meterRegistry,
                                @Value("${spring.application.name}") String serviceName, Clock clock) {
        this.cleanupRepository = cleanupRepository;
        this.statusChecker = statusChecker;
        this.cleanupProperties = cleanupProperties;
        this.deleteCounter = Counter.builder("outbox.cleanup.deleted.total")
                .description("Total number of expired outbox_event rows deleted")
                .tag("service-name", serviceName)
                .register(meterRegistry);
        this.clock = clock;
    }

    @ConcurrencyLimit(limit = 1, policy = ConcurrencyLimit.ThrottlePolicy.REJECT)
    public CleanupStatus execute(SchedulePolicy schedulePolicy) {
        return execute(schedulePolicy, null);
    }

    @ConcurrencyLimit(limit = 1, policy = ConcurrencyLimit.ThrottlePolicy.REJECT)
    public CleanupStatus execute(SchedulePolicy schedulePolicy, @Nullable Duration retentionOverride) {

        if (schedulePolicy == SchedulePolicy.ENABLED_CLEANUP && !cleanupProperties.enabled()) {
            log.debug("Outbox cleanup skipped: disabled via configuration");
            return new CleanupStatus.Skipped(DISABLED_BY_CONFIG);
        }

        if (!statusChecker.isConnectorRunning()) {
            log.warn("Outbox cleanup skipped: Debezium connector is not RUNNING");
            return new CleanupStatus.Skipped(DEBEZIUM_CONNECTOR_NOT_RUNNING);
        }

        Duration effectiveRetention = Objects.requireNonNullElse(
                retentionOverride,
                cleanupProperties.retention()
        );

        Instant cutoff = Instant.now(clock).minus(effectiveRetention);
        var deletedTotal = deleteExpiredInBatches(cutoff, cleanupProperties.batchSize());
        if (deletedTotal > 0) {
            deleteCounter.increment(deletedTotal);
            log.info("Deleted {} expired outbox_event rows older than {}", deletedTotal, cutoff);
        }

        return new CleanupStatus.Completed(deletedTotal, cutoff);
    }

    private int deleteExpiredInBatches(Instant cutoff, @Min(1) @Max(10_000) int batchSize) {
        int total = 0;
        int deleted;
        do {
            deleted = cleanupRepository.deleteBatchOlderThan(cutoff, batchSize);
            total = total + deleted;
        } while (deleted == batchSize);
        return total;
    }
}
