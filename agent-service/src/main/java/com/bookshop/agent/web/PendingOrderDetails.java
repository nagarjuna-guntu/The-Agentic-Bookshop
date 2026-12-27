package com.bookshop.agent.web;

public record PendingOrderDetails(
        String title,
        String isbn,
        int quantity
) {
}
