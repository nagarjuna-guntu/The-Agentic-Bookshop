package com.bookshop.catalog.outbox;

public enum SkipReason {
    DISABLED_BY_CONFIG,
    DEBEZIUM_CONNECTOR_NOT_RUNNING,
    ALREADY_IN_PROGRESS
}
