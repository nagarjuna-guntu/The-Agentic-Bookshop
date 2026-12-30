package com.bookshop.order.outbox;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.WriteOperation;
import org.springframework.boot.actuate.endpoint.web.WebEndpointResponse;
import org.springframework.http.HttpStatus;
import org.springframework.resilience.InvocationRejectedException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Objects;

@Component
@Endpoint(id = "outbox-cleanup")
public class OutboxCleanupEndpoint {
    private final OutboxCleanupService cleanupService;

    public OutboxCleanupEndpoint(OutboxCleanupService cleanupService) {
        this.cleanupService = cleanupService;
    }

    @WriteOperation
    public WebEndpointResponse<CleanupResponse> trigger(@Nullable SchedulePolicy policy, @Nullable String retention) {

        SchedulePolicy resolvedPolicy = Objects.requireNonNullElse(
                policy,
                SchedulePolicy.ENABLED_CLEANUP);

        return switch (parseRetention(retention)) {
            case RetentionInput.Default() -> executeCleanup(resolvedPolicy, null);
            case RetentionInput.Custom(Duration value) -> executeCleanup(resolvedPolicy, value);
            case RetentionInput.Invalid(String reason) -> new WebEndpointResponse<>(
                    new CleanupResponse("INVALID_RETENTION", null, null, reason)
            );
        };
    }

    private WebEndpointResponse<CleanupResponse> executeCleanup(@Nullable SchedulePolicy policy,
                                                                @Nullable Duration retention) {
        try {
            CleanupStatus status = cleanupService.execute(policy, retention);
            return switch (status) {
                case CleanupStatus.Completed(int deleted, Instant cutoff) -> new WebEndpointResponse<>(
                        new CleanupResponse("COMPLETED", deleted, cutoff, null),
                        WebEndpointResponse.STATUS_OK);
                case CleanupStatus.Skipped(SkipReason reason) -> new WebEndpointResponse<>(
                        new CleanupResponse("SKIPPED", null, null, reason.description()),
                        HttpStatus.CONFLICT.value());
            };
        } catch (InvocationRejectedException e) {
            return new WebEndpointResponse<>(
                    new CleanupResponse("SKIPPED", null, null, SkipReason.ALREADY_IN_PROGRESS.description()),
                    HttpStatus.CONFLICT.value()
            );
        }
    }

    private RetentionInput parseRetention(@Nullable String retentionString) {
        return switch (retentionString) {
            case null -> new RetentionInput.Default();
            case String retention when retention.isBlank() -> new RetentionInput.Default();
            case String retention -> {
                try {
                    Duration parsed = Duration.parse(retention);
                    yield parsed.isNegative()
                            ? new RetentionInput.Invalid("Retention must not be negative.")
                            : new RetentionInput.Custom(parsed);
                } catch (DateTimeParseException _) {
                    yield new RetentionInput.Invalid("Invalid ISO-8601 duration format (e.g. PT15M, PT2H, P1D).");
                }
            }
        };
    }

    public record CleanupResponse(
            String status,
            @Nullable Integer deletedCount,
            @Nullable Instant cutoff,
            @Nullable String reason
    ) {
    }
}
