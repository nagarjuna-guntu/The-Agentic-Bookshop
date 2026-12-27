package com.bookshop.order.outbox;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.WriteOperation;
import org.springframework.boot.actuate.endpoint.web.WebEndpointResponse;
import org.springframework.http.HttpStatus;
import org.springframework.resilience.InvocationRejectedException;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@Endpoint(id = "outbox-cleanup")
public class OutboxCleanupEndpoint {
    private final OutboxCleanupService cleanupService;

    public OutboxCleanupEndpoint(OutboxCleanupService cleanupService) {
        this.cleanupService = cleanupService;
    }

    @WriteOperation
    public WebEndpointResponse<CleanupResponse> trigger(@Nullable SchedulePolicy policy) {

        SchedulePolicy resolvedPolicy = policy == null
                ? SchedulePolicy.ENABLED_CLEANUP
                : policy;

        try {
            CleanupStatus status = cleanupService.execute(resolvedPolicy);
            return switch (status) {
                case CleanupStatus.Completed(int deleted, Instant cutoff) -> new WebEndpointResponse<>(
                        new CleanupResponse(CleanupResponse.Status.COMPLETED, deleted, cutoff, null),
                        WebEndpointResponse.STATUS_OK
                );
                case CleanupStatus.Skipped(SkipReason reason) -> new WebEndpointResponse<>(
                        new CleanupResponse(CleanupResponse.Status.SKIPPED, null, null, reason),
                        HttpStatus.CONFLICT.value()
                );
            };
        } catch (InvocationRejectedException e) {
            return new WebEndpointResponse<>(
                    new CleanupResponse(CleanupResponse.Status.SKIPPED, null, null, SkipReason.ALREADY_IN_PROGRESS),
                    HttpStatus.CONFLICT.value()
            );
        }
    }

    public record CleanupResponse(
            Status status,
            @Nullable Integer deletedCount,
            @Nullable Instant cutoff,
            @Nullable SkipReason reason
    ) {
        public enum Status {
            COMPLETED,
            SKIPPED
        }
    }
}
