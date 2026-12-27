package com.bookshop.dispatch.event;


import java.time.Instant;
import java.util.UUID;

public record OrderDispatchedEvent(
        UUID eventId,
        String eventType,
        Long orderId,
        Instant occurredAt) implements OrderEvent {

    public static final String EVENT_TYPE = "order.dispatched";

    public static OrderDispatchedEvent of(UUID eventId, String eventType, Long orderId, Instant occurredAt) {
        return new OrderDispatchedEvent(eventId, eventType, orderId, occurredAt);
    }
}
