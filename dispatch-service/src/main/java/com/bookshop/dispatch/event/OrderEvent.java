package com.bookshop.dispatch.event;

import java.time.Instant;
import java.util.UUID;

public sealed interface OrderEvent permits OrderAcceptedEvent, OrderDispatchedEvent {
    UUID eventId();
    Long orderId();
    Instant occurredAt();
}
