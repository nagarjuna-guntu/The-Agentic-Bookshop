package com.bookshop.agent.application;

public record OrderSubmission(
        String toolCallKey,
        String idempotencyKey,
        String isbn,
        int quantity) {
}