package com.bookshop.catalog.outbox;

public enum SkipReason {
    DISABLED_BY_CONFIG("Cleanup is disabled by configuration."),
    DEBEZIUM_CONNECTOR_NOT_RUNNING("Debezium connector is not running."),
    ALREADY_IN_PROGRESS("Another cleanup execution is already in progress,");

    private final String description;

    SkipReason(String description) {
        this.description = description;
    }

    public String description() {
        return this.description;
    }
}
