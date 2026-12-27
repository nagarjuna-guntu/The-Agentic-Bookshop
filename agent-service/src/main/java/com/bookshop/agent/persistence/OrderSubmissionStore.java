package com.bookshop.agent.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

@Repository
public class OrderSubmissionStore {
    private final JdbcClient jdbcClient;

    public OrderSubmissionStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Creates the intent once, or returns the same still-pending intent when
     * the same parked tool call is inspected again.
     */
    @Transactional
    public OrderSubmission createPendingOrderSubmission(String sessionId, String toolCallKey,
                                                        String isbn, int quantity) {
        Assert.hasText(sessionId, "Session ID must not be blank.");
        Assert.hasText(toolCallKey, "Tool call key must not be blank.");
        Assert.hasText(isbn, "ISBN must not be blank.");
        Assert.isTrue(sessionId.length() <= 36, "Session ID must not exceed 36 characters.");
        Assert.isTrue(toolCallKey.length() <= 255, "Tool call key must not exceed 255 characters.");

        String normalizedIsbn = isbn.strip();
        Assert.hasText(normalizedIsbn, "ISBN must not be blank.");
        Assert.isTrue(normalizedIsbn.length() <= 13, "ISBN must not exceed 13 characters.");
        Assert.isTrue(quantity >= 1 && quantity <= 5,
                "Order quantity must be from 1 to 5.");
        jdbcClient.sql("""
                        INSERT INTO agent_order_submission (
                            session_id, tool_call_key, idempotency_key, isbn, quantity, status)
                        VALUES (
                            :sessionId, :toolCallKey, :idempotencyKey, :isbn, :quantity, 'PENDING')
                        ON CONFLICT DO NOTHING
                        """)
                .param("sessionId", sessionId)
                .param("toolCallKey", toolCallKey)
                .param("idempotencyKey", UUID.randomUUID().toString())
                .param("isbn", normalizedIsbn)
                .param("quantity", quantity)
                .update();
        OrderSubmission current = findPendingForSession(sessionId)
                .orElseThrow(() -> new IllegalStateException(
                        "No pending order submission intent exists for this conversation."));
        if (!current.toolCallKey().equals(toolCallKey)) {
            throw new IllegalStateException(
                    "Another order approval is already pending for this conversation.");
        }
        assertSameOrder(current, normalizedIsbn, quantity);
        return current;
    }

    /**
     * Returns the latest order submission so a retry after a successful-but-unobserved
     * response can reuse its key. A declined order submission is never executable.
     */
    @Transactional(readOnly = true)
    public OrderSubmission loadMatchingOrderSubmission(String sessionId, String isbn, int quantity) {
        Assert.hasText(sessionId, "Session ID must not be blank.");
        Assert.hasText(isbn, "ISBN must not be blank.");
        Assert.isTrue(quantity >= 1 && quantity <= 5,
                "Order quantity must be from 1 to 5.");
        String normalizedIsbn = isbn.strip();
        OrderSubmission current = findLatestForSession(sessionId)
                .orElseThrow(() -> new IllegalStateException(
                        "No order submission intent exists for this conversation."));
        if (current.status() == OrderSubmission.Status.DECLINED) {
            throw new IllegalStateException(
                    "The order submission intent was declined and cannot be executed.");
        }
        assertSameOrder(current, normalizedIsbn, quantity);
        return current;
    }

    @Transactional
    public void completeOrderSubmission(String sessionId, String toolCallKey) {
        Assert.hasText(sessionId, "Session ID must not be blank.");
        Assert.hasText(toolCallKey, "Tool call key must not be blank.");
        Assert.isTrue(sessionId.length() <= 36, "Session ID must not exceed 36 characters.");
        Assert.isTrue(toolCallKey.length() <= 255, "Tool call key must not exceed 255 characters.");
        int updated = jdbcClient.sql("""
                        UPDATE agent_order_submission
                        SET status = 'COMPLETED', updated_at = CURRENT_TIMESTAMP
                        WHERE session_id = :sessionId
                            AND tool_call_key = :toolCallKey
                            AND status = 'PENDING'
                        """)
                .param("sessionId", sessionId)
                .param("toolCallKey", toolCallKey)
                .update();
        if (updated == 0) { // in case of retry or timeout
            OrderSubmission existing = requireByToolCall(sessionId, toolCallKey);
            if (existing.status() != OrderSubmission.Status.COMPLETED) {
                throw new IllegalStateException("Could not complete the order submission intent.");
            }
        }
    }

    @Transactional
    public void declineOrderSubmission(String sessionId, String toolCallKey) {
        Assert.hasText(sessionId, "Session ID must not be blank.");
        Assert.hasText(toolCallKey, "Tool call key must not be blank.");
        Assert.isTrue(sessionId.length() <= 36, "Session ID must not exceed 36 characters.");
        Assert.isTrue(toolCallKey.length() <= 255, "Tool call key must not exceed 255 characters.");
        int updated = jdbcClient.sql("""
                        UPDATE agent_order_submission
                        SET status = 'DECLINED', updated_at = CURRENT_TIMESTAMP
                        WHERE session_id = :sessionId
                            AND tool_call_key = :toolCallKey
                            AND status = 'PENDING'
                        """)
                .param("sessionId", sessionId)
                .param("toolCallKey", toolCallKey)
                .update();
        if (updated == 0) { // when user not approved again
            OrderSubmission existing = requireByToolCall(sessionId, toolCallKey);
            if (existing.status() != OrderSubmission.Status.DECLINED) {
                throw new IllegalStateException("Could not decline the order submission intent.");
            }
        }
    }

    private Optional<OrderSubmission> findLatestForSession(String sessionId) {
        return jdbcClient.sql("""
                        SELECT session_id, tool_call_key, idempotency_key, isbn, quantity, status
                        FROM agent_order_submission
                        WHERE session_id = :sessionId
                        ORDER BY intent_id DESC
                        LIMIT 1
                        """)
                .param("sessionId", sessionId)
                .query(this::mapRow)
                .optional();
    }

    private OrderSubmission requireByToolCall(String sessionId, String toolCallKey) {
        return jdbcClient.sql("""
                        SELECT session_id, tool_call_key, idempotency_key, isbn, quantity, status
                        FROM agent_order_submission
                        WHERE session_id = :sessionId AND tool_call_key = :toolCallKey
                        """)
                .param("sessionId", sessionId)
                .param("toolCallKey", toolCallKey)
                .query(this::mapRow)
                .optional()
                .orElseThrow(() -> new IllegalStateException(
                        "Order submission intent was not found."));
    }

    private void assertSameOrder(OrderSubmission current, String isbn, int quantity) {
        if (!current.isbn().equals(isbn) || current.quantity() != quantity) {
            throw new IllegalStateException(
                    "Order arguments do not match the persisted submission intent.");
        }
    }

    private Optional<OrderSubmission> findPendingForSession(String sessionId) {
        return jdbcClient.sql("""
                        SELECT session_id, tool_call_key, idempotency_key, isbn, quantity, status
                        FROM agent_order_submission
                        WHERE session_id = :sessionId AND status = 'PENDING'
                        ORDER BY intent_id DESC
                        LIMIT 1
                        """)
                .param("sessionId", sessionId)
                .query(this::mapRow)
                .optional();
    }

    private OrderSubmission mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
        return new OrderSubmission(
                resultSet.getString("session_id"),
                resultSet.getString("tool_call_key"),
                resultSet.getString("idempotency_key"),
                resultSet.getString("isbn"),
                resultSet.getInt("quantity"),
                OrderSubmission.Status.valueOf(resultSet.getString("status")));
    }
}
