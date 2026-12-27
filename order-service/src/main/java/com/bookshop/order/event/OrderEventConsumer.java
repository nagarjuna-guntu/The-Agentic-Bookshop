package com.bookshop.order.event;


import com.bookshop.order.domain.OrderRepository;
import com.bookshop.order.domain.OrderStatus;
import com.bookshop.order.web.OrderMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Slf4j
public class OrderEventConsumer {

    private final OrderRepository orderRepository;
    private final OrderMapper orderMapper;

    public OrderEventConsumer(OrderRepository orderRepository, OrderMapper orderMapper) {
        this.orderRepository = orderRepository;
        this.orderMapper = orderMapper;
    }

    @Transactional
    public void consumeOrderDispatchedEvent(OrderDispatchedEvent orderDispatched) {
        orderRepository.findById(orderDispatched.orderId())
                .map(order -> orderMapper.toDispatchedOrder(order, orderDispatched.occurredAt()))
                .map(orderRepository::save)
                .orElseThrow();
        log.atDebug()
                .addKeyValue("event-type", orderDispatched.eventType())
                .addKeyValue("event-id", orderDispatched.eventId())
                .addKeyValue("order-id", orderDispatched.orderId())
                .log("Saved an event [{}] at Order-Service", orderDispatched.eventType());
    }
}
