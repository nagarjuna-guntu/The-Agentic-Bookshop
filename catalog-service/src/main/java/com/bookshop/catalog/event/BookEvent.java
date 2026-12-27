package com.bookshop.catalog.event;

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
        @JsonSubTypes.Type(value = BookCreatedEvent.class, name = BookCreatedEvent.EVENT_TYPE),
        @JsonSubTypes.Type(value = BookUpdatedEvent.class, name = BookUpdatedEvent.EVENT_TYPE)
})
public sealed interface BookEvent permits BookCreatedEvent, BookUpdatedEvent {
    UUID eventId();
    Instant occurredOn();
}
