package com.bookshop.catalog.outbox;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Repository
@Transactional
public class OutboxCleanupRepository {

    private static final String DELETE_BATCH_SQL = """
            WITH expired AS (
                SELECT id
                FROM outbox_event
                WHERE occurred_at < :cutoff
                ORDER BY occurred_at
                LIMIT :limit
                FOR UPDATE SKIP LOCKED
            )
            DELETE FROM outbox_event o
            USING expired e
            WHERE o.id = e.id
            """;
    private final JdbcClient jdbcClient;

    public OutboxCleanupRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public int deleteBatchOlderThan(Instant cutoff, int batchSize) {
        return jdbcClient.sql(DELETE_BATCH_SQL)
                .param("cutoff", OffsetDateTime.ofInstant(cutoff, ZoneOffset.UTC))
                .param("limit", batchSize)
                .update();
    }
}
