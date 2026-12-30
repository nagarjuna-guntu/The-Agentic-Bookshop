package com.bookshop.agent.web;

import java.util.UUID;

public record OrderConfirmationResponse(
        UUID conversationId,
        String assistantMessage,
        OrderPreview orderPreview
) implements AgentResponse {
}
