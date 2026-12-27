package com.bookshop.agent.application;

import com.bookshop.agent.persistence.OrderSubmissionStore;
import org.springframework.stereotype.Service;

@Service
public class OrderSubmissionService {
    private final OrderSubmissionStore submissionStore;

    public OrderSubmissionService(OrderSubmissionStore submissionStore) {
        this.submissionStore = submissionStore;
    }

    /** Creates the pending intent, or verifies/reuses the one for this parked call. */
    public void createPendingOrderSubmission(String sessionId, String toolCallKey, String isbn, int quantity) {
        submissionStore.createPendingOrderSubmission(sessionId, toolCallKey, isbn, quantity);
    }

    /** Returns the order submission data required to construct and complete the MCP request. */
    public OrderSubmission loadMatchingOrderSubmission(String sessionId, String isbn, int quantity) {
        var persisted = submissionStore.loadMatchingOrderSubmission(sessionId, isbn, quantity);
        return new OrderSubmission(persisted.toolCallKey(), persisted.idempotencyKey(),
                persisted.isbn(), persisted.quantity());
    }

    public void completeOrderSubmission(String sessionId, String toolCallKey) {
        submissionStore.completeOrderSubmission(sessionId, toolCallKey);
    }

    public void declineOrderSubmission(String sessionId, String toolCallKey) {
        submissionStore.declineOrderSubmission(sessionId, toolCallKey);
    }
}
