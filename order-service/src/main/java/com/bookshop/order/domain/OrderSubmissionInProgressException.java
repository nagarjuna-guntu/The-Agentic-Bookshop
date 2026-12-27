package com.bookshop.order.domain;

public class OrderSubmissionInProgressException extends RuntimeException {
    public OrderSubmissionInProgressException(String message) {
        super(message);
    }
}
