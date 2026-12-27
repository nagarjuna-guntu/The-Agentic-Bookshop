package com.bookshop.catalog.outbox;

import java.time.Instant;

public sealed interface CleanupStatus {
    record Completed(int deletedCount, Instant cutoff) implements CleanupStatus {}
    record Skipped(SkipReason reason) implements CleanupStatus {}
}
