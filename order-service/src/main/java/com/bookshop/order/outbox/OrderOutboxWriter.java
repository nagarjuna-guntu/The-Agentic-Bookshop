package com.bookshop.order.outbox;

import com.bookshop.order.event.OrderAcceptedEvent;
import com.bookshop.order.event.OrderDispatchedEvent;
import com.bookshop.order.event.OrderEvent;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.ZoneOffset;

@Component
@Transactional
@Slf4j
public class OrderOutboxWriter {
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

    public OrderOutboxWriter(JdbcClient jdbcClient, JsonMapper jsonMapper,
                             Tracer tracer,
                             @Value("${spring.application.name}") String serviceName) {
        this.jdbcClient = jdbcClient;
        this.jsonMapper = jsonMapper;
        this.tracer = tracer;
        this.serviceName = serviceName;
    }

    public void append(OrderEvent event) {
        switch (event) {
            case OrderAcceptedEvent accepted -> outboxAppend(accepted);
            case OrderDispatchedEvent _ ->
                    throw new IllegalStateException("Invalid event [%s] for order service outbox table"
                            .formatted(OrderDispatchedEvent.EVENT_TYPE));
        }
    }

    private void outboxAppend(OrderAcceptedEvent event) {
        String traceParent = currentTraceParent();
        var payload = jsonMapper.writerFor(OrderEvent.class).writeValueAsString(event);
        var inserted = jdbcClient.sql(INSERT_SQL)
                .param("id", event.eventId())
                .param("aggregateType", "order")
                .param("aggregateId", event.orderId())
                .param("type", event.eventType())
                .param("payload", payload)
                .param("occurredAt", event.occurredAt().atOffset(ZoneOffset.UTC))
                .param("traceparent", traceParent)
                .param("sourceService", serviceName)
                .update();
        if (inserted != 1) {
            throw new IllegalStateException(
                    "Expected one outbox row for event %s; inserted %d"
                            .formatted(event.eventId(), inserted));
        }
        log.atDebug()
                .addKeyValue("event-type", event.eventType())
                .addKeyValue("event-id", event.eventId())
                .addKeyValue("order-id", event.orderId())
                .log("The event [{}] append success at out-box table.", event.eventType());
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
}
