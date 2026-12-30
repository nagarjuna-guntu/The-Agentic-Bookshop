package com.bookshop.agent.application;

import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Service;

@Service
public class OrderApprovalService {

    private final OrderToolConfirmationHandler toolConfirmationHandler;
    private final OrderSubmissionService orderSubmissions;
    private final BookSelectionService bookSelections;

    public OrderApprovalService(
            OrderToolConfirmationHandler toolConfirmationHandler,
            OrderSubmissionService orderSubmissions,
            BookSelectionService bookSelections) {
        this.toolConfirmationHandler = toolConfirmationHandler;
        this.orderSubmissions = orderSubmissions;
        this.bookSelections = bookSelections;
    }

    public PendingOrder pendingOrder(String sessionId) {
        var pendingCall = toolConfirmationHandler.loadPendingOrderToolCall(sessionId);
        // The key is persisted before returning the approval preview.
        orderSubmissions.createPendingOrderSubmission(sessionId, pendingCall.toolCallKey(),
                pendingCall.isbn(), pendingCall.quantity());

        var selectedBook = bookSelections.findByIsbn(sessionId, pendingCall.isbn());
        return new PendingOrder(
                pendingCall.toolName(), selectedBook.title(),
                pendingCall.isbn(), pendingCall.quantity(),
                selectedBook.price());
    }

    public ChatResponse decide(String sessionId, boolean approved) {
        var pendingCall = toolConfirmationHandler.loadPendingOrderToolCall(sessionId);
        // Persist/reuse the application-owned key before the parked tool call can run.
        orderSubmissions.createPendingOrderSubmission(sessionId, pendingCall.toolCallKey(),
                pendingCall.isbn(), pendingCall.quantity());
        ChatResponse response = toolConfirmationHandler.resumeOrderToolCall(sessionId,
                pendingCall.toolCallKey(), approved);
        if (!approved) {
            // A declined tool call is not executed. Persist the decision after resume succeeds.
            orderSubmissions.declineOrderSubmission(sessionId, pendingCall.toolCallKey());
        }
        return response;
    }

    public record PendingOrder(String toolName, String title, String isbn, int quantity, Double unitPrice) {
    }
}
