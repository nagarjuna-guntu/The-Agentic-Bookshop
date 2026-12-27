package com.bookshop.agent.config;

import com.bookshop.agent.application.OrderSubmission;
import com.bookshop.agent.application.OrderSubmissionService;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.*;

import java.util.Arrays;

@NullMarked
public final class OrderToolCallbackDecorator implements ToolCallbackProvider {
    private static final String IDEMPOTENCY_FIELD = "idempotencyKey";
    private static final String ISBN_FIELD = "isbn";
    private static final String QUANTITY_FIELD = "quantity";
    private static final String APPLICATION_KEY_INSTRUCTION = "The application supplies the idempotency key; do not provide one.";


    private final ToolCallbackProvider callbackProvider;
    private final OrderSubmissionService submissionService;
    private final JsonMapper jsonMapper;

    public OrderToolCallbackDecorator(ToolCallbackProvider callbackProvider, OrderSubmissionService submissionService, JsonMapper jsonMapper) {
        this.callbackProvider = callbackProvider;
        this.submissionService = submissionService;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public ToolCallback[] getToolCallbacks() {
        return Arrays.stream(callbackProvider.getToolCallbacks())
                .map(this::decorateIfOrderTool)
                .toArray(ToolCallback[]::new);
    }

    private ToolCallback decorateIfOrderTool(ToolCallback toolCallback) {
        String toolName = toolCallback.getToolDefinition().name();
        return switch (toolName) {
            case AgentToolNames.ORDER_PLACE_ORDER -> new OrderToolCallback(toolCallback, submissionService, jsonMapper);
            default -> toolCallback;
        };
    }

    private static final class OrderToolCallback implements ToolCallback {

        private final ToolCallback toolCallback;
        private final OrderSubmissionService submissionService;
        private final JsonMapper jsonMapper;
        private final ToolDefinition toolDefinition;

        public OrderToolCallback(ToolCallback toolCallback, OrderSubmissionService submissionService, JsonMapper jsonMapper) {
            this.toolCallback = toolCallback;
            this.submissionService = submissionService;
            this.jsonMapper = jsonMapper;
            this.toolDefinition = stripIdempotencyFromSchema(toolCallback.getToolDefinition(), jsonMapper);
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return toolDefinition;
        }

        @Override
        public ToolMetadata getToolMetadata() {
            return toolCallback.getToolMetadata();
        }

        @Override
        public String call(String toolInput) {
            throw new IllegalStateException("ToolContext with a session ID is required for order execution.");
        }

        @Override
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            Assert.notNull(toolContext, "ToolContext is required for order execution.");
            Assert.notNull(toolContext.getContext(), "ToolContext context is required.");
            String sessionId = getSessionConversationId(toolContext);
            ObjectNode argumentsNode = parseArguments(toolInput);
            String isbn = extractIsbn(argumentsNode.get(ISBN_FIELD));
            int quantity = parseQuantity(argumentsNode.get(QUANTITY_FIELD));
            // Normalize to the actual JSON types expected by the MCP schema.
            argumentsNode.put(ISBN_FIELD, isbn);
            argumentsNode.put(QUANTITY_FIELD, quantity);
            OrderSubmission orderSubmission = submissionService.loadMatchingOrderSubmission(sessionId, isbn, quantity);
            // Do not trust or preserve a key that may have come from model input.
            argumentsNode.put(IDEMPOTENCY_FIELD, orderSubmission.idempotencyKey());
            String sanitizedToolInput = toolInputAsJson(argumentsNode);
            String result = toolCallback.call(sanitizedToolInput, toolContext);
            // A thrown error/timeout leaves the record pending; a retry uses the same key.
            submissionService.completeOrderSubmission(sessionId, orderSubmission.toolCallKey());
            return result;
        }

        private String getSessionConversationId(ToolContext toolContext) {
            Object sessionValue = toolContext.getContext().get(SessionMemoryAdvisor.SESSION_ID_CONTEXT_KEY);
            return switch (sessionValue) {
                case String sessionId when StringUtils.hasText(sessionId) -> sessionId;
                default -> throw new IllegalStateException("Missing session ID in ToolContext for order execution.");
            };
        }

        private int parseIntStrict(String raw) {
            try {
                return Integer.parseInt(raw);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Invalid integer string for [quantity]: '" + raw + "'", ex);
            }
        }

        private ToolDefinition stripIdempotencyFromSchema(ToolDefinition original, JsonMapper jsonMapper) {
            try {
                JsonNode root = jsonMapper.readTree(original.inputSchema());
                if (!(root instanceof ObjectNode schema)) {
                    throw new IllegalStateException(
                            "Order tool input schema must be a JSON object.");
                }

                if (schema.get("properties") instanceof ObjectNode properties) {
                    properties.remove(IDEMPOTENCY_FIELD);
                }
                if (schema.get("required") instanceof ArrayNode required) {
                    for (int index = required.size() - 1; index >= 0; index--) {
                        if (IDEMPOTENCY_FIELD.equals(required.get(index).asString())) {
                            required.remove(index);
                        }
                    }
                }
                String originalDescription = StringUtils.hasText(original.description())
                        ? original.description().strip() + "\n\n"
                        : "";
                return DefaultToolDefinition.builder()
                        .name(original.name())
                        .description(originalDescription + APPLICATION_KEY_INSTRUCTION)
                        .inputSchema(jsonMapper.writeValueAsString(root))
                        .build();
            } catch (JacksonException exception) {
                throw new IllegalStateException("Could not sanitize the order tool schema.", exception);
            }
        }

        private String extractIsbn(@Nullable JsonNode isbnNode) {
            Assert.notNull(isbnNode, "isbnNode must not be null.");
            Assert.isTrue(!isbnNode.isNull(), "Missing required argument [isbn].");

            // Handles both string ("9780134685991") and unquoted numeric ISBNs
            String isbn = switch (isbnNode) {
                case StringNode stringNode -> stringNode.stringValue();
                case NumericNode numericNode -> numericNode.asString();
                default -> throw new IllegalArgumentException("Argument [isbn] must be a string or number.");
            };
            Assert.hasText(isbn, "Order ISBN must not be blank.");
            Assert.isTrue(isbn.length() <= 13, "Order ISBN must not exceed 13 characters.");
            return isbn.strip();
        }

        private int parseQuantity(@Nullable JsonNode quantityNode) {
            Assert.notNull(quantityNode, "quantityNode must not be null.");
            Assert.isTrue(!quantityNode.isNull(), "Missing required argument [quantity].");
            int quantity = switch (quantityNode) {
                case NumericIntNode intNode -> intNode.intValue();
                case NumericNode numNode when numNode.isIntegralNumber() && numNode.canConvertToInt() ->
                        numNode.intValue();
                case StringNode stringNode -> parseIntStrict(stringNode.stringValue().strip());
                default ->
                        throw new IllegalArgumentException("Argument [quantity] must be an integer or numeric string.");
            };
            Assert.isTrue(quantity >= 1 && quantity <= 5,
                    "Order quantity must be from 1 to 5.");
            return quantity;
        }

        private ObjectNode parseArguments(String toolInput) {
            Assert.hasText(toolInput, "Tool input JSON must not be blank.");
            try {
                return switch (jsonMapper.readTree(toolInput)) {
                    case ObjectNode objectNode -> objectNode;
                    default -> throw new IllegalArgumentException("Order tool input must be a JSON object.");
                };
            } catch (JacksonException exception) {
                throw new IllegalArgumentException("Invalid order tool input JSON.", exception);
            }
        }

        private String toolInputAsJson(ObjectNode arguments) {
            try {
                return jsonMapper.writeValueAsString(arguments);
            } catch (JacksonException exception) {
                throw new IllegalStateException(
                        "Could not serialize order tool input.", exception);
            }
        }
    }
}
