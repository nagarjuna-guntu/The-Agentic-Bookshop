package com.bookshop.order.event;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.function.Consumer;

@Configuration
@Slf4j
public class OrderDispatchedEventConfig {

    @Bean
    public Consumer<OrderDispatchedEvent> orderDispatchedEventConsumer(OrderEventConsumer eventConsumer) {
        return dispatched -> {
            log.atDebug()
                    .addKeyValue("event-type", dispatched.eventType())
                    .addKeyValue("event-id", dispatched.eventId())
                    .addKeyValue("order-id", dispatched.orderId())
                    .log("Consumed an event [{}] at Order-Service.", dispatched.eventType());
            eventConsumer.consumeOrderDispatchedEvent(dispatched);
        };
    }
}
