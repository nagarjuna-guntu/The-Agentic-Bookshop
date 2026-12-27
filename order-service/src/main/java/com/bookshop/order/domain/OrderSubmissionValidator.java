package com.bookshop.order.domain;

import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

@Component
public class OrderSubmissionValidator {

    private static final int MAX_ISBN_LENGTH = 13;
    private static final int MIN_QUANTITY = 1;
    private static final int MAX_QUANTITY = 5;
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 64;

    public ValidatedOrderSubmission validate(
            String isbn,
            Integer quantity,
            String idempotencyKey) {
        Assert.hasText(isbn, "ISBN must not be blank");
        String normalizedIsbn = isbn.strip();
        Assert.isTrue(normalizedIsbn.length() <= MAX_ISBN_LENGTH,
                "ISBN must not exceed 13 characters");
        Assert.notNull(quantity, "quantity must not be null");
        Assert.isTrue(quantity >= MIN_QUANTITY && quantity <= MAX_QUANTITY,
                "quantity must be between 1 and 5");
        Assert.hasText(idempotencyKey, "idempotencyKey must not be blank");
        String normalizedIdempotencyKey = idempotencyKey.strip();
        Assert.isTrue(normalizedIdempotencyKey.length() <= MAX_IDEMPOTENCY_KEY_LENGTH,
                "idempotencyKey must not exceed 64 characters");
        return new ValidatedOrderSubmission(
                normalizedIsbn,
                quantity,
                normalizedIdempotencyKey);

    }
    public record ValidatedOrderSubmission(
            String isbn,
            int quantity,
            String idempotencyKey) {
    }
}
