---
sessionId: session-261223-071036-h1mi
---

# Requirements

### Goal
Keep explicit response types for assistant outcomes and make a persisted book choice actionable by displayed number or `selectionId`, then preserve the existing explicit order-confirmation flow.

### Scope
- Represent ordinary completion, book selection, and pending order confirmation with distinct response records; include only fields meaningful for each outcome.
- Keep `ChatRequest` and `ConfirmRequest` as separate request DTOs and keep `/chat` and `/confirm`; do not add a selection endpoint. Extend `/chat` message handling to resolve an unambiguous displayed number or returned `selectionId` to the persisted catalog choice.
- Carry the resolved choice through a follow-up quantity turn when needed, and ensure the order call parked for confirmation uses that selected ISBN.
- Preserve the existing `status` discriminator values and the useful response fields; clients must tolerate outcome-specific fields being absent rather than receiving unrelated `null`/empty values.
- Do not change catalog/order-service behavior or how catalog choices are captured; extend only agent-side choice-selection persistence and handling as needed.

# Technical Design

### Current implementation
- `AgentResponse` and its three response records are used by `AgentChatService` and both controller routes; `ChatRequest` and `ConfirmRequest` remain separate.
- Catalog choices are persisted by `BookSelectionService`/`BookSelectionStore`. Before this change, the LLM alone interpreted selection references, and the selected option was not retained across turns.
- `OrderApprovalService` parks/resumes the order tool; the order callback receives an application-managed idempotency key through the existing decorator.

### Proposed response contract
Replace `AgentReply` with a sealed `AgentResponse` interface and three web response records:
- `AssistantMessageResponse(conversationId, assistantMessage)` for `COMPLETED`.
- `BookSelectionResponse(conversationId, assistantMessage, bookChoices)` for `AWAITING_BOOK_SELECTION`; copy the choices defensively and normalize null to an empty immutable list.
- `OrderConfirmationResponse(conversationId, assistantMessage, pendingOrder)` for `AWAITING_CONFIRMATION`, using a small top-level `PendingOrderDetails(toolName, isbn, quantity)` DTO rather than coupling the web layer to the application service's nested record.

Use Jackson's named polymorphic type metadata on `AgentResponse` with the existing `status` strings as the discriminator. This keeps the familiar `status` field in JSON, avoids a second status property on each record, and lets the serializer emit only the fields belonging to the selected variant. Retire `Status` if it has no remaining usages. Keep `PendingApproval` and `OrderPreview` out of this change because the current approval service does not provide their extra identifier, expiry, title, or price data.

In `AgentChatService`, have the outcome mapper return `OrderConfirmationResponse` for a parked turn, `BookSelectionResponse` when saved choices exist, and `AssistantMessageResponse` otherwise. Change both controller methods to declare the common `AgentResponse` return type; keep route paths and request DTOs unchanged. The confirm route can return any response variant produced by the resumed assistant turn, just as the current shared mapper allows.

# Testing

### Validation approach
- Add serialization tests proving each concrete response emits its expected `status` discriminator and only its relevant payload fields.
- Add `AgentChatService` tests for ordinary completion, non-empty book choices, and parked approval; verify the response type and conversation ID for each branch.
- Add controller/API coverage confirming `/chat` and `/confirm` keep their existing request shapes and route behavior while returning the correct variant JSON. The current agent test is only a context-load smoke test, so it does not cover these contracts.
- Test that `/chat` resolves an ordinal and a `selectionId` only against that conversation's saved choices, carries a selection across a quantity follow-up, and does not allow the pending order ISBN to differ from the selected choice; then verify the existing confirmation endpoint executes the parked order only after approval.
- Run the agent module tests and compile against the pinned Jackson/Spring Boot versions; specifically verify polymorphic serialization through the controller's interface return type.

# Delivery Steps

### ✓ Step 1: Define explicit response variants
The web layer has one response contract per assistant outcome, with a stable JSON status discriminator.

- Replace `AgentReply` with sealed `AgentResponse` and add `AssistantMessageResponse`, `BookSelectionResponse`, and `OrderConfirmationResponse` under `agent-service/src/main/java/com/bookshop/agent/web/`.
- Add top-level `PendingOrderDetails` for the currently available confirmation preview fields.
- Configure Jackson subtype names to match `COMPLETED`, `AWAITING_BOOK_SELECTION`, and `AWAITING_CONFIRMATION`; remove `Status` only if no remaining code references it.
- Add focused serialization tests for the discriminator and variant-specific fields.

### ✓ Step 2: Map service outcomes and preserve the API flow
Chat and confirmation return the appropriate concrete response without changing their requests or routes.

- Update `AgentChatService` outcome mapping and all response construction paths to return the matching variant.
- Update `AgentController.chat` and `AgentController.confirm` to return `AgentResponse`; keep `ChatRequest`, `ConfirmRequest`, `/chat`, and `/confirm` unchanged.
- Test ordinary completion, saved book choices, pending approval, and resumed confirmation results; verify response JSON and existing conversation-ID behavior through the controller.

### x Step 3: Resolve ordinal and selection-ID choices through chat
The existing chat endpoint deterministically maps a user's displayed number or `selectionId` to a saved choice and uses that choice's ISBN for any approved order.

- Resolve only unambiguous one-based ordinals or UUID selection IDs belonging to the current conversation; reject stale, malformed, or foreign IDs without placing an order.
- Preserve the selected choice across a follow-up message for quantity, while clearing it when a new catalog search replaces the choice set or the order flow finishes.
- Add service tests for ordinal and ID selection, multi-turn quantity collection, invalid references, selected-ISBN enforcement, and approval/decline behavior; run the agent-service tests.
- Implementation and focused test sources are present, but Gradle test execution was rejected and could not be verified in this session.