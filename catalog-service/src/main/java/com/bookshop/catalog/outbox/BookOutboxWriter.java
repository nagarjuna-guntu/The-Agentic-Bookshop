package com.bookshop.catalog.outbox;

import com.bookshop.catalog.event.BookCreatedEvent;
import com.bookshop.catalog.event.BookEvent;
import com.bookshop.catalog.event.BookUpdatedEvent;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.ZoneOffset;
import java.util.Objects;

@Component
@Slf4j
public class BookOutboxWriter {

    private static final String INSERT_SQL = """
        INSERT INTO outbox_event
            (id, aggregate_type, aggregate_id, type, payload, occurred_at, traceparent, source_service)
        VALUES
            (:id, :aggregateType, :aggregateId, :type,
             CAST(:payload AS jsonb), :occurredAt, :traceparent, :sourceService)
        """;

    private final JdbcClient jdbcClient;
    private final JsonMapper jsonMapper;
    private final Tracer tracer;
    private final String serviceName;

    public BookOutboxWriter(JdbcClient jdbcClient, JsonMapper jsonMapper,
                            Tracer tracer,
                            @Value("${spring.application.name}") String serviceName) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient, "jdbcClient can not be null.");
        this.jsonMapper = Objects.requireNonNull(jsonMapper, "jsonMapper can not be null.");
        this.tracer = Objects.requireNonNull(tracer, "tracer can not be null.");
        this.serviceName = Objects.requireNonNull(serviceName, "serviceName can not be null.");
    }

    public void append(BookEvent event) {
        var metadata = switch (event) {
            case BookCreatedEvent created -> new OutboxMetadata(created.eventType(), created.isbn());
            case BookUpdatedEvent updated -> new OutboxMetadata(updated.eventType(), updated.isbn());
        };
        outboxAppend(event, metadata);
    }

    private void outboxAppend(BookEvent event, OutboxMetadata metadata) {
        String traceParent = currentTraceParent();

        var payload = jsonMapper.writerFor(BookEvent.class).writeValueAsString(event);
        var inserted = jdbcClient.sql(INSERT_SQL)
                .param("id", event.eventId())
                .param("aggregateType", "book")
                .param("aggregateId", metadata.aggregateId())
                .param("type", metadata.eventType())
                .param("payload", payload)
                .param("occurredAt", event.occurredOn().atOffset(ZoneOffset.UTC))
                .param("traceparent", traceParent)
                .param("sourceService", serviceName)
                .update();
        if (inserted != 1) {
            throw new IllegalStateException(
                    "Expected one outbox row for event %s; inserted %d"
                            .formatted(event.eventId(), inserted));
        }

        log.atDebug()
                .addKeyValue("event-type", metadata.eventType())
                .addKeyValue("event-id", event.eventId())
                .addKeyValue("book-isbn", metadata.aggregateId)
                .log("The event [{}] append success at out-box table.", metadata.eventType());
    }

    private @Nullable String currentTraceParent() {
        return switch (tracer.currentSpan()) {
            case Span span  -> {
                var traceContext = span.context();
                String flags = Boolean.TRUE.equals(traceContext.sampled()) ? "01" : "00";
                yield "00-%s-%s-%s".formatted(traceContext.traceId(), traceContext.spanId(), flags);
            }
            case null -> null;
        };
    }

    private record OutboxMetadata(String eventType, String aggregateId) {
    }
}
