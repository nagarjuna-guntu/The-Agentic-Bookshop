package com.bookshop.dispatch.event;


import java.time.Instant;
import java.util.UUID;

public record OrderAcceptedEvent(
        UUID eventId,
        String eventType,
        Long orderId,
        Instant occurredAt
) implements OrderEvent {
    public static final String EVENT_TYPE = "order.accepted";

    public static OrderAcceptedEvent of(UUID eventId, String eventType, Long orderId, Instant occurredAt) {
        return new OrderAcceptedEvent(eventId, eventType, orderId, occurredAt);
    }
}
