# The Agentic Bookshop

A Java and Spring microservices demo for browsing a book catalog, chatting with an AI bookshop assistant, placing explicitly approved orders, and processing order-dispatch events.

## Services

| Service | Port | Responsibility |
|---|---:|---|
| `edge-service` | 4000 | API gateway for catalog, order, and assistant routes; also provides order summaries. |
| `catalog-service` | 4001 | Book catalog REST API and MCP book-search tool; uses PostgreSQL/pgvector and Redis. |
| `order-service` | 4002 | Order REST API and MCP order-placement tool; validates book details with the catalog service and persists orders. |
| `dispatch-service` | 4003 | Consumes accepted-order events, simulates dispatch, and publishes dispatch events. |
| `agent-service` | 4004 | Ollama-powered conversational assistant using catalog and order MCP tools, persistent conversation state, and an explicit order-approval step. |

Each service is an independent Gradle project with its own wrapper; there is no root-level Gradle build.

## Architecture

[![Download the architecture diagram as a PNG](architecture.png)](architecture.png)

<details>
<summary>Mermaid source</summary>

```mermaid
flowchart LR
    User[User / Client] -->|HTTP :4000| Edge[Edge Service]

    Edge -->|Catalog REST| Catalog[Catalog Service]
    Edge -->|Order REST| Order[Order Service]
    Edge -->|Assistant REST| Agent[Agent Service]
    Edge -.->|Order summary calls| Order
    Edge -.->|Order summary book details| Catalog

    Agent -->|MCP: catalog search| Catalog
    Agent -->|MCP: place order| Order
    Agent -->|Chat model| Ollama[Ollama]
    Agent --> AgentDB[(PostgreSQL: agent state)]

    Catalog --> CatalogDB[(PostgreSQL: catalog, pgvector, outbox)]
    Catalog --> Redis[(Redis cache)]
    Catalog -->|Embeddings| Ollama

    Order --> OrderDB[(PostgreSQL: orders, outbox)]
    Order -->|Book lookup| Catalog

    CatalogDB -->|Outbox CDC| Debezium[Debezium Connect]
    OrderDB -->|Outbox CDC| Debezium
    Debezium --> Kafka[(Kafka)]
    Kafka -->|orders.accepted.v1| Dispatch[Dispatch Service]
    Dispatch -->|orders.dispatched.v1| Kafka
    Kafka -->|orders.dispatched.v1| Order

    Edge -.->|OTLP telemetry| LGTM[Grafana LGTM]
    Catalog -.->|OTLP telemetry| LGTM
    Agent -.->|OTLP telemetry| LGTM
    Order -.->|OTLP telemetry| LGTM
    Dispatch -.->|OTLP telemetry| LGTM
```

</details>

The edge service routes client requests to the catalog, order, and assistant services. For order summaries, it combines order and catalog information. The assistant uses Ollama for chat and calls the catalog and order MCP tools; an order requires a separate explicit confirmation.

Catalog and order changes are written to PostgreSQL outbox tables. Debezium publishes those events to Kafka. The dispatch service consumes accepted-order events, simulates dispatch, and publishes dispatched-order events, which the order service consumes to update order status.

## Technology

- Java 27 and Spring Boot; Spring AI for the assistant, MCP tools, and vector search.
- PostgreSQL with pgvector, Redis, and Apache Kafka.
- Debezium PostgreSQL outbox connectors for publishing events to Kafka.
- Docker Compose development dependencies and Grafana LGTM/OpenTelemetry observability.

## Requirements

- Java 27 and Docker with the Compose plugin.
- Ollama for the assistant and catalog embeddings; Ollama is not included in the Compose configuration.

The configured Ollama models are `llama3.2` for chat and `nomic-embed-text-v2-moe` for catalog embeddings. Make both available in Ollama before using the assistant or catalog vector-search functionality.

## Local development

Start the infrastructure defined in Compose:

```powershell
docker compose -f deployment/docker/docker-compose.yaml up -d
```

The Compose file does not build application images. Build an image for each app service from its own directory, using the image name expected by Compose. For example:

```powershell
Push-Location catalog-service
.\gradlew.bat bootBuildImage --imageName=catalog-service
Pop-Location
```

Repeat for `order-service`, `dispatch-service`, and `edge-service`, using that service's directory and image name. Then start the app-profile services:

```powershell
docker compose -f deployment/docker/docker-compose.yaml --profile apps up -d
```

The `apps` profile currently starts `edge-service`, `catalog-service`, `order-service`, and `dispatch-service`. The `agent-service` definition is commented out, so run it separately or configure an agent container and add it to Compose. To run it locally, ensure PostgreSQL, catalog, and order services are available on localhost, start Ollama, then run:

```powershell
Push-Location agent-service
.\gradlew.bat bootRun
Pop-Location
```

The agent defaults to Ollama at `http://localhost:11434`, catalog MCP at `http://localhost:4001/mcp`, and order MCP at `http://localhost:4002/mcp`. If the catalog runs in a container, set `OLLAMA_BASE_URL` to an Ollama address reachable from that container. The current Compose gateway points to `http://agent-service:4004`, which is unavailable until an agent container is configured.

After the application migrations have created the outbox tables, initialize the Debezium connectors:

```powershell
docker compose -f deployment/docker/docker-compose.yaml --profile cdc-init run --rm debezium-init
```

Run tests from an individual service directory:

```powershell
.\gradlew.bat test
```

On macOS or Linux, use `./gradlew` instead of `gradlew.bat`.

## API overview

- Catalog: `GET /books`, `GET /books/search?query=...`, `GET /books/{ISBN}`, plus catalog write operations.
- Orders: `GET /orders`, `GET /orders/{id}`, and `POST /orders` (requires an `Idempotency-Key` header).
- Assistant: `POST /api/books/assistant/chat` and `POST /api/books/assistant/confirm`.
- Order summary: `GET /order-summaries/{orderId}` on the edge service.

The assistant can search the catalog and propose book choices. Discussing or choosing a book is not purchase approval; placing an order requires a specific book, quantity, and explicit user approval.

## Local development tools

The Compose configuration exposes PostgreSQL on `5432`, Redis on `6379`, Kafka on `29092`, Debezium Connect on `8083`, Grafana LGTM on `3000` (OTLP on `4317`/`4318`), DBGate on `8085`, RedisInsight on `5540`, and Kafka UI on `8090`.

Compose database credentials and service configuration are for local development only; do not use them as production credentials.