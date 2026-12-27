package com.bookshop.agent.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

@Repository
public class BookSelectionStore {
    private static final int MAX_CHOICES = 5;

    private final JdbcClient jdbcClient;

    public BookSelectionStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Transactional
    public void replaceForSession(String sessionId, List<BookSelection> selections) {
        Assert.hasText(sessionId, "Session ID must not be blank.");
        Assert.notNull(selections, "Book selections must not be null.");
        Assert.isTrue(selections.size() <= MAX_CHOICES,
                "At most five book selections can be stored.");
        jdbcClient.sql("""
                        DELETE FROM agent_book_selection
                        WHERE session_id = :sessionId
                        """)
                .param("sessionId", sessionId)
                .update();
        selections.forEach(selection -> insertSelection(sessionId, selection));
    }

    @Transactional(readOnly = true)
    public List<BookSelection> findForSession(String sessionId) {
        Assert.hasText(sessionId, "Session ID must not be blank.");
        return jdbcClient.sql("""
                SELECT selection_id, isbn, title, author, price, publisher, position
                FROM agent_book_selection
                WHERE session_id = :sessionId
                ORDER BY position
                """)
                .param("sessionId", sessionId)
                .query(this::mapRow)
                .list();

    }

    private BookSelection mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
        double priceValue = resultSet.getDouble("price");
        Double price = resultSet.wasNull() ? null : priceValue;
        return new BookSelection(
                UUID.fromString(resultSet.getString("selection_id")),
                resultSet.getString("isbn"),
                resultSet.getString("title"),
                resultSet.getString("author"),
                price,
                resultSet.getString("publisher"),
                resultSet.getInt("position"));
    }

    private void insertSelection(String sessionId, BookSelection selection) {
        jdbcClient.sql("""
                        INSERT INTO agent_book_selection (
                            selection_id, session_id, isbn, title, author, price, publisher, position)
                        VALUES (
                            :selectionId, :sessionId, :isbn, :title, :author, :price, :publisher, :position)
                        """)
                .param("selectionId", selection.selectionId())
                .param("sessionId", sessionId)
                .param("isbn", selection.isbn())
                .param("title", selection.title())
                .param("author", selection.author())
                .param("price", selection.price())
                .param("publisher", selection.publisher())
                .param("position", selection.position())
                .update();
    }
}
