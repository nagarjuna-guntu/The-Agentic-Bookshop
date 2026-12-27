package com.bookshop.order.event;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.time.Instant;
import java.util.UUID;

@JsonTypeInfo(
        use = JsonTypeInfo.Id.NAME,
        include = JsonTypeInfo.As.PROPERTY,
        property = "eventType",
        visible = true
)
@JsonSubTypes({
        @JsonSubTypes.Type(value = OrderAcceptedEvent.class, name = OrderAcceptedEvent.EVENT_TYPE),
        @JsonSubTypes.Type(value = OrderDispatchedEvent.class, name = OrderDispatchedEvent.EVENT_TYPE)
})
public sealed interface OrderEvent permits OrderAcceptedEvent, OrderDispatchedEvent {
    UUID eventId();
    Long orderId();
    Instant occurredAt();
}
