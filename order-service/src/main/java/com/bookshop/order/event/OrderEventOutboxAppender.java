package com.bookshop.order.event;

import com.bookshop.order.domain.Order;
import com.bookshop.order.outbox.OrderOutboxWriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
@Slf4j
public class OrderEventOutboxAppender {

    private final OrderOutboxWriter outboxWriter;

    public OrderEventOutboxAppender(OrderOutboxWriter outboxWriter) {
        this.outboxWriter = outboxWriter;
    }

    public void appendOrderAcceptedEvent(Order order) {
        switch (order.status()) {
            case ACCEPTED -> {
                var acceptedEvent = OrderAcceptedEvent.of(UUID.randomUUID(), OrderAcceptedEvent.EVENT_TYPE, order.id(), Instant.now());
                outboxWriter.append(acceptedEvent);
                log.atInfo()
                        .addKeyValue("event-type", acceptedEvent.eventType())
                        .addKeyValue("event-id", acceptedEvent.eventId())
                        .addKeyValue("order-id", acceptedEvent.orderId())
                        .log("The event [{}] has been appended to Order-Service out-box table.", acceptedEvent.eventType());
            }
            case DISPATCHED, REJECTED ->
                    throw new IllegalStateException("Invalid order status [%s] to append to outbox table in Order-Service."
                            .formatted(order.status()));
        }
    }
}
