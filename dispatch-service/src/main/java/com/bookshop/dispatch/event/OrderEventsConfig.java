package com.bookshop.dispatch.event;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.time.Instant;
import java.util.UUID;
import java.util.function.Function;

@Configuration
@Slf4j
public class OrderEventsConfig {

    @Bean
    Function<OrderAcceptedEvent, Message<OrderDispatchedEvent>> dispatchOrder() {
        return accepted -> {
            log.atDebug()
                    .addKeyValue("event-type", accepted.eventType())
                    .addKeyValue("event-id", accepted.eventId())
                    .addKeyValue("order-id", accepted.orderId())
                    .log("Received an event [{}] at Dispatch-Service.", accepted.eventType());
            OrderDispatchedEvent dispatched = simulateDispatch(accepted);
            log.atDebug()
                    .addKeyValue("event-type", dispatched.eventType())
                    .addKeyValue("event-id", dispatched.eventId())
                    .addKeyValue("order-id", dispatched.orderId())
                    .log("Published an event [{}] at Dispatch-Service.", dispatched.eventType());
            return MessageBuilder.withPayload(dispatched)
                    .setHeader(KafkaHeaders.KEY, accepted.orderId().toString())
                    .build();
        };
    }

    private OrderDispatchedEvent simulateDispatch(OrderAcceptedEvent accepted) {
        return OrderDispatchedEvent.of(UUID.randomUUID(), OrderDispatchedEvent.EVENT_TYPE, accepted.orderId(), Instant.now());
    }
}
