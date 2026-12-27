---
sessionId: session-261220-194832-12bg
---

# Requirements

### Goal
Add a local-learning `agent-service` that uses Spring AI to search books and request orders through MCP, while requiring an explicit user decision before any order tool executes.

### Scope
- Support catalog search, a separate book-selection step when results are ambiguous, and a distinct order-approval step.
- Use Spring AI Session JDBC and Session Turn advisor for the conversation and parked-turn history; use a small Spring Data JDBC table for selection/approval API state, expiry, retry state, and final outcome.
- Preserve order-side quantity/business validation and add reliable idempotency before enabling the model-mediated order flow.
- Keep the implementation unauthenticated and local-only, consistent with the current learning setup; Keycloak/gateway security is out of scope.

### Acceptance criteria
- A chat turn can search catalog and return a completed answer or `AWAITING_BOOK_SELECTION` with stable server-side choices.
- Selection does not place an order. An order tool request parks and returns `AWAITING_CONFIRMATION` with canonical book, quantity, quote, and expiry.
- Approval resumes the same parked turn; decline does not invoke order placement. Repeated decisions return saved state rather than executing again.
- Order success/rejection comes from the order service result, not assistant prose. Expired approvals close the parked turn through a denial decision.

# Technical Design

### Current implementation
- `agent-service/build.gradle` already uses Java 27, Spring Boot 4.2.1, Spring AI 2.1.1, Session JDBC, Spring Data JDBC, Flyway, and `spring-ai-session-turn-advisor` 0.12.0. `agent-service/src/main/resources/application.yaml` currently contains only the application name; `AgentServiceApplication.java` is a standard Boot entry point.
- `catalog-service/src/main/resources/application.yaml` configures a stateless synchronous MCP server. `catalog-service/src/main/java/com/bookshop/catalog/tools/CatalogTools.java` exposes `catalog_search_books`, but its current `if (StringUtils.hasText(query) || query.length() > 200)` condition is inverted and must be corrected.
- `order-service/src/main/resources/application.yaml` configures a stateless synchronous MCP server, but `order-service/src/main/java/com/bookshop/order/domain/OrderService.java` currently exposes only `submitOrder(isbn, quantity)` and has no idempotency implementation or MCP tool class in this checkout. `OrderRequest.java` limits quantity to 1–5; keep that rule at the service boundary too.
- `deployment/docker/docker-compose.yaml` already routes Edge to `agent-service:4004`, but the agent service block is commented out. `deployment/docker/postgresql/init.sh` creates only `polardb_catalog` and `polardb_order`.

### Key decisions
- Keep Spring AI Session JDBC as the source of conversation/tool/turn events and `TurnAdvisors` as the park/resume mechanism. Do not copy the full transcript or paused model reply into application tables.
- Use application JDBC records only for book-selection candidates and the approval lifecycle: opaque IDs, exact tool-call reference/fingerprint, preview, expiry, state, server-generated idempotency key, and persisted result. Claim approval atomically before resuming; never hold a transaction open across MCP/model calls.
- Expose only an explicit tool allowlist. Confirmation is configured for the exact `orders_place_order` name; prompts are not the enforcement gate. Ensure the order key is injected by an agent-owned callback/adapter from persisted approval state, not chosen as a model argument.
- Start with one selected book and one order call per turn. Treat ambiguous timeouts as unknown/reconcilable and rely on order-service idempotency for safe retries.

### Architecture
```mermaid
graph LR
    P[Postman] --> C[Agent REST API]
    C --> A[Agent application service]
    A --> S[Session JDBC and TurnAdvisors]
    A --> D[Selection and approval JDBC state]
    A --> M[ChatClient with allowlisted tools]
    M --> MC[Catalog MCP]
    M --> G[Confirmed order callback]
    G --> MO[Order MCP]
    MO --> O[Order application service and database]
```

The chat service drives tool-capable turns and inspects parked state; a separate approval endpoint validates/claims the saved approval and resumes the same session without adding a new user message. The order MCP adapter delegates to the existing order application service, which remains authoritative for validation, price, and result.

### File structure
- Modify `catalog-service/src/main/java/com/bookshop/catalog/tools/CatalogTools.java` to correct validation and keep its bounded result contract.
- Add `order-service/src/main/java/com/bookshop/order/tools/OrderMcpTools.java`; extend `OrderService.java` and add a versioned migration after current `V4__create_outbox_event.sql` for idempotency persistence.
- Add agent configuration in `agent-service/src/main/resources/application.yaml` and `agent-service/src/main/java/com/bookshop/agent/config/AgentConfiguration.java`.
- Add agent web request/response records and controller under `agent-service/src/main/java/com/bookshop/agent/web/`; add chat/selection/approval orchestration under `agent-service/src/main/java/com/bookshop/agent/application/`.
- Add Spring Data JDBC selection/approval records and repositories under `agent-service/src/main/java/com/bookshop/agent/persistence/`, with an application migration under `agent-service/src/main/resources/db/migration/`.
- Modify `deployment/docker/postgresql/init.sh` and `deployment/docker/docker-compose.yaml` to create/configure the agent database and enable the local agent service.

# Validation

### Agent-checkable scenarios
- Validate catalog tool rejection of null, blank, and oversized queries, plus bounded results and the no-match response.
- Verify order MCP input and shared-service validation for missing ISBN and quantities outside 1–5; verify same idempotency key + same payload returns the original result and a changed payload is rejected.
- Verify multiple catalog matches require a saved candidate selection; a selection ID outside the saved candidate set is rejected and selection alone never orders.
- Verify the order call is parked before execution; approval executes the exact saved call, decline does not execute it, duplicate approval does not repeat it, and expired approval resumes with denial.
- Verify accepted/rejected order results and ambiguous downstream failures are reported without claiming success or blindly replaying a purchase.
- Verify PostgreSQL migrations, agent startup, MCP connectivity, and the full local Compose/Postman search → select → approve/decline flow.

# Delivery Steps

### * Step 1: Complete catalog and order MCP contracts
Catalog search and order placement have validated, bounded MCP contracts backed by the existing application services.
- Correct the inverted query condition in `catalog-service/src/main/java/com/bookshop/catalog/tools/CatalogTools.java` and preserve its compact candidate output.
- Add `order-service/src/main/java/com/bookshop/order/tools/OrderMcpTools.java` with ISBN and quantity validation, then enforce the same quantity rule in `order-service/src/main/java/com/bookshop/order/domain/OrderService.java`.
- Add order idempotency persistence and a Flyway migration after the existing V4; same-key/same-payload retries return the existing outcome, while key reuse for different arguments fails.
- Add tests for invalid input, accepted/rejected order mapping, and idempotent retry behavior.

###   Step 2: Configure agent model, sessions, and MCP clients
The agent starts with PostgreSQL-backed Spring AI sessions and connects to the catalog and order MCP servers using explicit tool exposure.
- Configure datasource, Flyway, Session JDBC schema mode, Ollama model settings, MCP Streamable HTTP connections, request timeouts, and port `4004` in `agent-service/src/main/resources/application.yaml`.
- Add `AgentConfiguration.java` to build the `ChatClient`, Session/Turn advisors, and an allowlisted tool provider; configure order confirmation for the exact exposed tool name.
- Keep catalog and order clients separately identifiable so unrelated order tools are not automatically exposed.
- Add focused configuration/context tests for tool filtering and required properties.

###   Step 3: Implement chat and persisted book selection
Chat requests can search the catalog and require a server-validated selection before an ambiguous result can proceed toward ordering.
- Add chat DTOs/controller and `AgentChatService` orchestration under `agent-service/src/main/java/com/bookshop/agent/`.
- Create or reuse a server-generated session ID and pass it to the Session advisor; return the full turn status rather than only response text.
- Persist candidate choices, quantity, and expiry in a Spring Data JDBC selection record/table; return opaque selection IDs and resolve them only against the saved candidate set.
- Add a selection endpoint that continues the same session using canonical selected book data; test empty, single, and multiple-match paths and ensure selection never places an order.

###   Step 4: Add approval persistence and park-resume endpoints
A parked order request can be explicitly approved or declined through a durable, retry-safe HTTP workflow.
- Add an approval migration/entity/repository for approval ID, session and tool-call reference, argument fingerprint, preview, idempotency key, expiry, lifecycle state, and stored outcome; do not duplicate Session event history.
- Detect parked turns with `TurnService`, validate the exact tool name/ISBN/quantity against the selected book, and return a canonical order preview with an opaque approval ID.
- Add the approval endpoint: atomically claim the record, build decisions for the pending calls, then resume through `TurnStatusAdvisor` without a new user message; use an agent-owned callback/adapter to supply the persisted idempotency key.
- Persist completed, declined, expired, and ambiguous/unknown outcomes; make duplicate decisions return current state and expire parked turns by resuming them with denial.
- Test approval, decline, duplicate/concurrent decisions, mismatch, expiry, and downstream timeout behavior.

###   Step 5: Wire local Compose and verify end-to-end flow
The local stack can run the agent and supports the complete Postman conversation flow.
- Add `polardb_agent` creation to `deployment/docker/postgresql/init.sh` and enable/configure the agent block in `deployment/docker/docker-compose.yaml` with database, model, and MCP service URLs.
- Use Compose DNS names for catalog/order/database endpoints and the configured Ollama host/service endpoint; retain local-only port exposure for this unauthenticated learning version.
- Verify startup/migrations and exercise search → selection → order preview → approval and decline using the real MCP services.
- Confirm order-service results are returned as authoritative structured outcomes and no order is created before approval.