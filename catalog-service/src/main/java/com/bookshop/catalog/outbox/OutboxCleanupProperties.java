package com.bookshop.catalog.outbox;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.outbox.cleanup")
@Validated
public record OutboxCleanupProperties(
        boolean enabled,
        @NotBlank String cron,
        @NotNull Duration retention,
        @Min(1) @Max(10_000) int batchSize,
        @NotBlank String connectorStatusUrl
) {
}
