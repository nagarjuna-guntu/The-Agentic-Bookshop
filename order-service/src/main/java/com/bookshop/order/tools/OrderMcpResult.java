package com.bookshop.order.tools;

import com.bookshop.order.domain.OrderStatus;
import com.bookshop.order.web.OrderResponse;

public record OrderMcpResult(
        Long orderId,
        String isbn,
        String bookName,
        Double orderTotal,
        Integer quantity,
        OrderStatus status,
        String reason
) {
    public static OrderMcpResult from(OrderResponse response) {
        return new OrderMcpResult(
                response.id(),
                response.bookIsbn(),
                response.bookName(),
                response.orderTotal(),
                response.quantity(),
                response.status(),
                response.reason());
    }
}
