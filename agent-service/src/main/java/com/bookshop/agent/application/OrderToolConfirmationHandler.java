package com.bookshop.agent.application;

import com.bookshop.agent.config.AgentToolNames;
import org.springaicommunity.session.turn.ToolConfirmationQuestion;
import org.springaicommunity.session.turn.TurnService;
import org.springaicommunity.session.turn.advisor.TurnStatusAdvisor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.model.tool.ToolCallDecision;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.session.SessionEvent;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

@Service
public class OrderToolConfirmationHandler {

    private final ChatClient chatClient;
    private final TurnService turnService;
    private final JsonMapper jsonMapper;

    public OrderToolConfirmationHandler(
            ChatClient chatClient,
            TurnService turnService,
            JsonMapper jsonMapper) {
        this.chatClient = chatClient;
        this.turnService = turnService;
        this.jsonMapper = jsonMapper;
    }

    public PendingOrderToolCall loadPendingOrderToolCall(String sessionId) {
        Assert.hasText(sessionId, "Session ID must not be blank.");
        if (isTurnNotParked(sessionId)) {
            throw new IllegalStateException("No pending order approval for this conversation.");
        }

        ToolConfirmationQuestion question = pendingQuestion(sessionId);
        ToolConfirmationQuestion.ToolCall orderCall = pendingOrderToolCall(question);
        OrderToolArguments arguments = parseOrderArguments(orderCall.arguments());

        return new PendingOrderToolCall(
                orderCall.key(), orderCall.name(), arguments.isbn(), arguments.quantity());
    }

    public ChatResponse resumeOrderToolCall(String sessionId, String expectedToolCallKey, boolean approved) {
        Assert.hasText(sessionId, "Session ID must not be blank.");
        Assert.hasText(expectedToolCallKey, "Tool call key must not be blank.");
        if (isTurnNotParked(sessionId)) {
            throw new IllegalStateException("No pending order approval for this conversation.");
        }

        ToolConfirmationQuestion question = pendingQuestion(sessionId);
        ToolConfirmationQuestion.ToolCall orderCall = pendingOrderToolCall(question);
        if (!orderCall.key().equals(expectedToolCallKey)) {
            throw new IllegalStateException(
                    "The pending order changed before the approval decision was applied.");
        }

        List<ToolCallDecision> decisions = question.toolCalls().stream()
                .map(toolCall -> decisionForToolCall(toolCall, orderCall.key(), approved))
                .toList();

        // Resume the parked turn; do not start a new user turn.
        return chatClient.prompt()
                .advisors(TurnStatusAdvisor.decisions(
                        sessionId, new ToolCallDecisions(decisions)))
                .call()
                .chatResponse();
    }

    private ToolConfirmationQuestion pendingQuestion(String sessionId) {
        SessionEvent event = turnService.pendingQuestion(sessionId);
        if (event == null) {
            throw new IllegalStateException("No pending tool confirmation was found.");
        }
        return ToolConfirmationQuestion.from(event);
    }

    private ToolConfirmationQuestion.ToolCall pendingOrderToolCall(ToolConfirmationQuestion question) {
        List<ToolConfirmationQuestion.ToolCall> pendingCalls = question.toolCalls().stream()
                .filter(ToolConfirmationQuestion.ToolCall::awaitingDecision)
                .toList();

        if (pendingCalls.size() != 1
            || !AgentToolNames.ORDER_PLACE_ORDER.equals(pendingCalls.getFirst().name())) {
            throw new IllegalStateException("Expected one pending order tool call.");
        }
        return pendingCalls.getFirst();
    }

    private ToolCallDecision decisionForToolCall(ToolConfirmationQuestion.ToolCall toolCall, String pendingOrderCallKey,
            boolean approved) {
        if (!toolCall.awaitingDecision()) {
            return ToolCallDecision.allow(toolCall.key());
        }
        if (!toolCall.key().equals(pendingOrderCallKey)) {
            throw new IllegalStateException("Unexpected pending tool call.");
        }
        return approved
                ? ToolCallDecision.allow(toolCall.key())
                : ToolCallDecision.deny(toolCall.key(), "The user declined the order.");
    }

    private boolean isTurnNotParked(String sessionId) {
        return !turnService.status(sessionId).isParked();
    }

    private OrderToolArguments parseOrderArguments(String argumentsJson) {
        Assert.hasText(argumentsJson, "Order tool arguments must not be blank.");
        try {
            return jsonMapper.readValue(argumentsJson, OrderToolArguments.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not parse order tool arguments.", exception);
        }
    }

    public record PendingOrderToolCall(
            String toolCallKey,
            String toolName,
            String isbn,
            int quantity) {
    }

    private record OrderToolArguments(String isbn, int quantity) {
        private OrderToolArguments {
            Assert.hasText(isbn, "Missing or invalid order argument [isbn].");
            Assert.isTrue(quantity >= 1 && quantity <= 5,
                    "Order quantity must be an integer from 1 to 5.");
            isbn = isbn.strip();
        }
    }
}