package com.bookshop.order.domain;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class OrderIdempotencyStore {
    private final JdbcClient jdbcClient;

    public OrderIdempotencyStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public boolean tryReserve(String key, String isbn, int quantity) {
        return jdbcClient.sql("""
                INSERT INTO order_idempotency (
                    idempotency_key, isbn, quantity, state)
                VALUES (
                    :key, :isbn, :quantity, 'IN_PROGRESS')
                ON CONFLICT (idempotency_key) DO NOTHING
                """)
                .param("key", key)
                .param("isbn", isbn)
                .param("quantity", quantity)
                .update() == 1;
    }
    public Optional<IdempotencyRecord> find(String key) {
        return jdbcClient.sql("""
                SELECT isbn, quantity, state, order_id
                FROM order_idempotency
                WHERE idempotency_key = :key
                """)
                .param("key", key)
                .query((resultSet, rowNumber) -> {
                    var orderIdValue = resultSet.getLong("order_id");
                    Long orderId = resultSet.wasNull() ? null : orderIdValue;
                    return IdempotencyRecord.of(
                            resultSet.getString("isbn"),
                            resultSet.getInt("quantity"),
                            State.valueOf(resultSet.getString("state")),
                            orderId
                            );
                })
                .optional();
    }
    public void complete(String key, long orderId) {
        int updated = jdbcClient.sql("""
                UPDATE order_idempotency
                SET state = 'COMPLETED', order_id = :orderId
                WHERE idempotency_key = :key
                    AND state = 'IN_PROGRESS'
                """)
                .param("orderId", orderId)
                .param("key", key)
                .update();
        if (updated != 1) {
            throw new IllegalStateException(
                    "Could not complete the idempotency record for key [%s] ".formatted(key));
        }

    }
    public enum State {
        IN_PROGRESS,
        COMPLETED
    }
    public record IdempotencyRecord(
            String isbn,
            int quantity,
            State state,
            Long orderId) {
        public static IdempotencyRecord of(String isbn, int quantity, State state, Long orderId) {
            return new IdempotencyRecord(isbn, quantity, state, orderId);
        }
    }
}
