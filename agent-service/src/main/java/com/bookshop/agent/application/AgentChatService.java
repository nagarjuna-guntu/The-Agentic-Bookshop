package com.bookshop.agent.application;

import com.bookshop.agent.web.*;
import org.springaicommunity.session.turn.TurnService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;

@Service
public class AgentChatService {
    private final ChatClient chatClient;
    private final TurnService turnService;
    private final ConversationSessionManager sessionManager;
    private final OrderApprovalService orderApprovals;
    private final BookSelectionService bookSelections;

    public AgentChatService(ChatClient chatClient, TurnService turnService, ConversationSessionManager sessionManager, OrderApprovalService orderApprovals, BookSelectionService bookSelections) {
        this.chatClient = chatClient;
        this.turnService = turnService;
        this.sessionManager = sessionManager;
        this.orderApprovals = orderApprovals;
        this.bookSelections = bookSelections;
    }

    public AgentResponse chat(UUID conversationId, String message) {
        String sessionId = sessionManager.resolveSessionId(conversationId);
        // check its saved choices for confirmation pending.
        if (isTurnParked(sessionId)) {
            return awaitingConfirmation(sessionId);
        }

        // Choices belong to the previous turn; a catalog callback in this turn can save fresh ones.
        //bookSelections.clear(sessionId);

        //get the previous book selections if any, before calling catalog for new search
        List<BookChoice> previousChoices = bookSelections.loadSavedBookChoicesForSession(sessionId);

        ChatResponse response = chatClient.prompt()
                .user(message)
                .advisors(SessionAdvisors.session(sessionId))
                .call()
                .chatResponse();
        return responseAfterChatTurn(sessionId, response, previousChoices);
    }

    public AgentResponse confirm(UUID conversationId, boolean approved) {
        String sessionId = sessionManager.requireExistingSession(conversationId);
        if (!isTurnParked(sessionId)) {
            throw new IllegalStateException("No pending order approval for this conversation.");
        }
        ChatResponse response = orderApprovals.decide(sessionId, approved);
        //clear book selections after order-confirmation return
        bookSelections.clear(sessionId);
        return responseAfterConfirmationTurn(sessionId, response);
    }
    private AgentResponse responseAfterConfirmationTurn(String sessionId, ChatResponse response) {
        return new AssistantMessageResponse(UUID.fromString(sessionId), extractAssistantMessage(response));
    }

    private AgentResponse responseAfterChatTurn(String sessionId, ChatResponse response, List<BookChoice> choicesBeforeTurn) {
        if (isTurnParked(sessionId)) {
            return awaitingConfirmation(sessionId);
        }
        String assistantMessage = extractAssistantMessage(response);
        List<BookChoice> currentChoices = bookSelections.loadSavedBookChoicesForSession(sessionId);
        if (hasNewChoices(choicesBeforeTurn, currentChoices)) {
            return new BookSelectionResponse(
                    UUID.fromString(sessionId), assistantMessage, currentChoices);
        }
        return new AssistantMessageResponse(UUID.fromString(sessionId), assistantMessage);

    }

    private String extractAssistantMessage(ChatResponse response) {
        if (response == null || response.getResult() == null) {
            return "I couldn't generate a response. Please try again.";
        }
        String text = response.getResult().getOutput().getText();
        return StringUtils.hasText(text) ? text
                : "I couldn't generate a response. Please try again.";
    }

    private AgentResponse awaitingConfirmation(String sessionId) {
        OrderApprovalService.PendingOrder pending = orderApprovals.pendingOrder(sessionId);
        Double unitPrice = pending.unitPrice();
        Double lineTotal = unitPrice == null ? null : unitPrice * pending.quantity();
        return new OrderConfirmationResponse(
                UUID.fromString(sessionId),
                "Review the order details and approve or decline.",
                new OrderPreview(
                        pending.title(), pending.isbn(),
                        pending.quantity(), unitPrice, lineTotal)
        );
    }

    private boolean hasNewChoices(List<BookChoice> previousChoices, List<BookChoice> currentChoices) {
        boolean currentChoicesNotEmpty = !currentChoices.isEmpty();
        boolean choicesChanged = !selectionIds(previousChoices).equals(selectionIds(currentChoices));
        return currentChoicesNotEmpty && choicesChanged;
    }

    private List<UUID> selectionIds(List<BookChoice> choices) {
        return choices.stream().map(BookChoice::selectionId).toList();
    }
    private boolean isTurnParked(String sessionId) {
        return turnService.status(sessionId).isParked();
    }
}
