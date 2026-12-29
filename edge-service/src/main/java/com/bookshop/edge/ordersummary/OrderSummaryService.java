package com.bookshop.edge.ordersummary;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

@Service
@NullMarked
public class OrderSummaryService {
    private final OrderService orderService;
    private final CatalogService catalogService;

    public OrderSummaryService(OrderService orderService, CatalogService catalogService) {
        this.orderService = orderService;
        this.catalogService = catalogService;
    }

    public Mono<OrderSummaryResponse> getOrderSummary(Long orderId) {
        Assert.notNull(orderId, "Order ID must not be null.");
        Assert.isTrue(orderId > 0, "Order ID must be positive.");
        return orderService.findOrderById(orderId)
                .flatMap(order -> catalogService.findBookByIsbn(order.bookIsbn())
                        .map(book -> toResponse(order, book))
                        .switchIfEmpty(Mono.fromSupplier(() -> toResponse(order, null)))
                        .onErrorResume(WebClientResponseException.NotFound.class,
                                _ -> Mono.just(toResponse(order, null))))
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Order [%s] not found".formatted(orderId))))
                .onErrorMap(WebClientResponseException.NotFound.class,
                        _ -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order [%s] not found".formatted(orderId)));

    }

    private OrderSummaryResponse toResponse(Order order, @Nullable Book book) {
        var bookSummary = new OrderSummaryResponse.BookSummary(
                order.bookIsbn(), order.bookName(),
                book == null ? null : book.author(),
                book == null ? 0.0 : book.price(),
                book == null ? null : book.publisher()
        );
        return new OrderSummaryResponse(
                order.id(),
                bookSummary,
                order.quantity(),
                order.orderTotal(),
                order.status(),
                order.createdDate(),
                order.reason()
        );
    }
}
