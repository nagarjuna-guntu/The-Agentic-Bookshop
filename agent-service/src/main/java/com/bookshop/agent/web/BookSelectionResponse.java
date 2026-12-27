package com.bookshop.agent.web;

import java.util.List;
import java.util.UUID;

public record BookSelectionResponse(
        UUID conversationId,
        String assistantMessage,
        List<BookChoice> bookChoices
) implements AgentResponse {

    public BookSelectionResponse {
        bookChoices = bookChoices == null ? List.of() : List.copyOf(bookChoices);
    }
}
