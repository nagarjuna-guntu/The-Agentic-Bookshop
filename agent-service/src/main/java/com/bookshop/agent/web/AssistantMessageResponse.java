package com.bookshop.agent.web;

import java.util.UUID;

public record AssistantMessageResponse(
        UUID conversationId,
        String assistantMessage
) implements AgentResponse {
}
