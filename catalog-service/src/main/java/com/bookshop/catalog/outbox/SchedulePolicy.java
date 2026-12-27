package com.bookshop.catalog.outbox;

public enum SchedulePolicy {
    /** Executes only when app.outbox.cleanup.enabled=true. */
    ENABLED_CLEANUP,
    /** Executes even when app.outbox.cleanup.enabled=false. */
    FORCE_CLEANUP
}
