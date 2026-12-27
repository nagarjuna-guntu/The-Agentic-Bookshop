package com.bookshop.order.domain;


import com.bookshop.order.book.Book;
import com.bookshop.order.book.BookClient;
import com.bookshop.order.book.Failure;
import com.bookshop.order.book.Success;
import com.bookshop.order.event.OrderEventOutboxAppender;
import com.bookshop.order.web.OrderMapper;
import com.bookshop.order.web.OrderResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@Slf4j
public class OrderService {
    private final OrderRepository orderRepository;
    private final BookClient bookClient;
    private final OrderMapper orderMapper;
    private final OrderEventOutboxAppender orderEventOutboxAppender;
    private final OrderSubmissionValidator orderSubmissionValidator;
    private final OrderIdempotencyStore orderIdempotencyStore;

    public OrderService(OrderRepository orderRepository, BookClient bookClient, OrderMapper orderMapper, OrderEventOutboxAppender orderEventOutboxAppender, OrderSubmissionValidator orderSubmissionValidator, OrderIdempotencyStore orderIdempotencyStore) {
        this.orderRepository = orderRepository;
        this.bookClient = bookClient;
        this.orderMapper = orderMapper;
        this.orderEventOutboxAppender = orderEventOutboxAppender;
        this.orderSubmissionValidator = orderSubmissionValidator;
        this.orderIdempotencyStore = orderIdempotencyStore;
    }

    public List<OrderResponse> findAll() {
        var orders = orderRepository.findAll();
        return orders.stream()
                .map(orderMapper::toOrderResponse)
                .toList();
    }

    public List<OrderResponse> findOrdersByUser(String userName) {
        var orders = orderRepository.findAllByCreatedBy(userName);
        return orders.stream()
                .map(orderMapper::toOrderResponse)
                .toList();
    }

    public Order saveAndAppendEvent(Order order) {
        Order savedOrder = orderRepository.save(order);
        switch (order.status()) {
            case ACCEPTED -> orderEventOutboxAppender.appendOrderAcceptedEvent(savedOrder);
            case DISPATCHED -> throw new IllegalStateException("Illegal Order state [%s] for outbox append."
                    .formatted(order.status()));
            case REJECTED -> {
            }
        }
        return savedOrder;
    }

    @Transactional
    public OrderResponse submitOrder(String isbn, int quantity, String idempotencyKey) {
        var orderSubmission = orderSubmissionValidator.validate(isbn, quantity, idempotencyKey);
        boolean reserved = orderIdempotencyStore.tryReserve(orderSubmission.idempotencyKey(), orderSubmission.isbn(), orderSubmission.quantity());
        if (!reserved) {
            return existingOrder(orderSubmission);
        }
        var order = switch (bookClient.getBook(orderSubmission.isbn())) {
            case Success(Book book) -> orderMapper.toAcceptedOrder(book, orderSubmission.quantity());
            case Failure(String reason, _) ->
                    orderMapper.toRejectedOrder(orderSubmission.isbn(), orderSubmission.quantity(), reason);
        };
        Order savedOrder = saveAndAppendEvent(order);
        orderIdempotencyStore.complete(orderSubmission.idempotencyKey(), savedOrder.id());
        return orderMapper.toOrderResponse(savedOrder);
    }

    private OrderResponse existingOrder(OrderSubmissionValidator.ValidatedOrderSubmission orderSubmission) {
        var existing = orderIdempotencyStore.find(orderSubmission.idempotencyKey())
                .orElseThrow(() -> new IllegalStateException(
                        "Idempotency record was not found after a duplicate key"));
        if (!Objects.equals(existing.isbn(), orderSubmission.isbn()) || existing.quantity() != orderSubmission.quantity()) {
            throw new IdempotencyKeyConflictException(
                    "Idempotency key was already used for a different order request");
        }
        if (Objects.isNull(existing.orderId()) || existing.state() != OrderIdempotencyStore.State.COMPLETED) {
            throw new OrderSubmissionInProgressException(
                    "The original order request is still in progress");
        }
        return orderRepository.findById(existing.orderId())
                .map(orderMapper::toOrderResponse)
                .orElseThrow(() -> new IllegalStateException(
                        "Idempotency record refers to a missing order"));
    }

    public Map<OrderStatus, List<OrderResponse>> findOrdersByStatus() {
        List<Order> orders = orderRepository.findAll();
        return orders.stream()
                .map(orderMapper::toOrderResponse)
                .collect(Collectors.groupingBy(OrderResponse::status));
    }

    public OrderResponse findOrderById(Long id) {
        return orderRepository.findById(id)
                .map(orderMapper::toOrderResponse)
                .orElseThrow(() -> new OrderNotFoundException("The order with ID %d not found".formatted(id)));
    }

}
