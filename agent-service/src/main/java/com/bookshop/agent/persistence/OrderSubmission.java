package com.bookshop.agent.persistence;

public record OrderSubmission(
        String sessionId,
        String toolCallKey,
        String idempotencyKey,
        String isbn,
        int quantity,
        Status status
) {
    public enum Status {
        PENDING,
        COMPLETED,
        DECLINED
    }
}
