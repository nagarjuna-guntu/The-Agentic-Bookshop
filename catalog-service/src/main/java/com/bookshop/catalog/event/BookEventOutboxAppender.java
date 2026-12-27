package com.bookshop.catalog.event;


import com.bookshop.catalog.domain.Book;
import com.bookshop.catalog.outbox.BookOutboxWriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
@Slf4j
public class BookEventOutboxAppender {

    private final BookOutboxWriter outboxWriter;

    public BookEventOutboxAppender(BookOutboxWriter outboxWriter) {
        this.outboxWriter = outboxWriter;
    }

    public void appendBookCreated(Book book) {
        BookCreatedEvent createdEvent = new BookCreatedEvent(
                UUID.randomUUID(),
                BookCreatedEvent.EVENT_TYPE,
                Instant.now(),
                book.isbn(),
                book.title(),
                book.author(),
                book.price(),
                book.publisher()
        );
        outboxWriter.append(createdEvent);
        log.atInfo()
                .addKeyValue("event-type", createdEvent.eventType())
                .addKeyValue("event-id", createdEvent.eventId())
                .addKeyValue("isbn", createdEvent.isbn())
                .log("Append an event [{}] in catalog-service outbox table", createdEvent.eventType());
    }

    public void appendBookUpdated(Book book) {
        BookUpdatedEvent updatedEvent = new BookUpdatedEvent(
                UUID.randomUUID(),
                BookUpdatedEvent.EVENT_TYPE,
                Instant.now(),
                book.isbn(),
                book.title(),
                book.author(),
                book.price(),
                book.publisher()
        );
        outboxWriter.append(updatedEvent);
        log.atInfo()
                .addKeyValue("event-type", updatedEvent.eventType())
                .addKeyValue("event-id", updatedEvent.eventId())
                .addKeyValue("isbn", updatedEvent.isbn())
                .log("Append an event [{}] success", updatedEvent.eventType());
    }

    public void appendBookEvents(Book book, BookEventType eventType) {
        switch (eventType) {
            case BOOK_CREATED -> appendBookCreated(book);
            case BOOK_UPDATED -> appendBookUpdated(book);
        }
    }
}
