package com.bookshop.edge.ordersummary;

import java.time.Instant;

public record OrderSummaryResponse(
        Long orderId,
        BookSummary book,
        Integer quantity,
        Double orderTotal,
        String status,
        Instant createdDate,
        String reason
) {

    public record BookSummary(
            String isbn, String title,
            String author, double price, String publisher) {
    }
}
