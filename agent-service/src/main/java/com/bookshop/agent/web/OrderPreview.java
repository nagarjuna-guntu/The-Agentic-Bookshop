package com.bookshop.agent.web;

public record OrderPreview(
        String title,
        String isbn,
        int quantity,
        Double unitPrice,
        Double lineTotal
) {
}
