package com.bookshop.catalog.event;

import java.time.Instant;
import java.util.UUID;

public record BookCreatedEvent(
        UUID eventId,
        String eventType,
        Instant occurredOn,
        String isbn,
        String title,
        String author,
        Double price,
        String publisher) implements BookEvent {
    public static final String EVENT_TYPE = "book.created";
}
