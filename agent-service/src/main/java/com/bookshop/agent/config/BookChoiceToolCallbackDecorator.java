package com.bookshop.agent.config;

import com.bookshop.agent.application.BookSelectionService;
import com.bookshop.agent.web.BookChoice;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.StringNode;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@NullMarked
@Slf4j
public final class BookChoiceToolCallbackDecorator implements ToolCallbackProvider {
    private static final TypeReference<List<CatalogSearchCallback.BookPayload>>
            BOOK_LIST_TYPE = new TypeReference<>() {};
    private final ToolCallbackProvider callbackProvider;
    private final BookSelectionService bookSelectionService;
    private final JsonMapper jsonMapper;

    public BookChoiceToolCallbackDecorator(ToolCallbackProvider callbackProvider, BookSelectionService bookSelectionService, JsonMapper jsonMapper) {
        this.callbackProvider = callbackProvider;
        this.bookSelectionService = bookSelectionService;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public ToolCallback[] getToolCallbacks() {
        return Arrays.stream(callbackProvider.getToolCallbacks())
                .map(this::decorateIfCatalogSearchTool)
                .toArray(ToolCallback[]::new);
    }

    private ToolCallback decorateIfCatalogSearchTool(ToolCallback toolCallback) {
        String toolName = toolCallback.getToolDefinition().name();
        return switch (toolName) {
            case AgentToolNames.CATALOG_SEARCH_BOOKS ->
                    new CatalogSearchCallback(toolCallback, bookSelectionService, jsonMapper);
            default -> toolCallback;
        };
    }

    private record CatalogSearchCallback(ToolCallback toolCallback, BookSelectionService bookSelectionService,
                                         JsonMapper jsonMapper) implements ToolCallback {

        @Override
        public ToolDefinition getToolDefinition() {
            return toolCallback.getToolDefinition();
        }

        @Override
        public ToolMetadata getToolMetadata() {
            return toolCallback.getToolMetadata();
        }

        @Override
        public String call(String toolInput) {
            throw new IllegalStateException(
                    "ToolContext with a session ID is required to remember catalog choices.");
        }

        @Override
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            Assert.notNull(toolContext, "ToolContext is required for catalog search.");
            Assert.notNull(toolContext.getContext(), "ToolContext context is required.");
            String sessionId = getSessionConversationId(toolContext);
            String result = toolCallback.call(toolInput, toolContext);
            log.debug("Catalog MCP Tool Results [{}]", result);
            List<BookChoice> choices = parseToolResult(result);
            bookSelectionService.saveOrReplaceForSession(sessionId, choices);
            return result;
        }

        private String getSessionConversationId(ToolContext toolContext) {
            Object sessionValue = toolContext.getContext().get(SessionMemoryAdvisor.SESSION_ID_CONTEXT_KEY);
            return switch (sessionValue) {
                case String sessionId when StringUtils.hasText(sessionId) -> sessionId;
                default -> throw new IllegalStateException("Missing session ID in ToolContext for catalog search.");
            };
        }

        private List<BookChoice> parseToolResult(String toolResult) {
            Assert.hasText(toolResult, "Tool Result JSON must not be blank.");
            try {
                JsonNode root = jsonMapper.readTree(toolResult);
                ArrayNode booksArray = resolveBooksArray(root);

                // Deserialize directly into typed Java records using Jackson 3
                List<BookPayload> payloads = jsonMapper.convertValue(booksArray, BOOK_LIST_TYPE);
                return payloads.stream()
                        .map(BookPayload::toBookChoice)
                        .toList();
            } catch (JacksonException | IllegalArgumentException exception) {
                throw new IllegalStateException(
                        "Could not parse the catalog MCP result into BookChoice list.", exception);
            }
        }

        private ArrayNode resolveBooksArray(JsonNode root) throws JacksonException {
            // 1. Check MCP structuredContent.books (primary when generateOutputSchema = true)
            if (root.path("structuredContent").path("books") instanceof ArrayNode structuredBooks) {
                return structuredBooks;
            }
            // 2. Check top-level books (if unwrapped)
            if (root.path("books") instanceof ArrayNode directBooks) {
                return directBooks;
            }
            // 3. Fallback: parse embedded JSON inside content[0].text
            return switch (root.path("content").path(0).path("text")) {
                case StringNode textNode when StringUtils.hasText(textNode.stringValue()) ->
                        switch (jsonMapper.readTree(textNode.stringValue()).path("books")) {
                            case ArrayNode embeddedBooks -> embeddedBooks;
                            default ->
                                    throw new IllegalStateException("Embedded content[0].text does not contain a 'books' array.");
                        };
                default -> throw new IllegalStateException("Catalog MCP result does not contain a 'books' array.");
            };
        }

        /**
         * Typed DTO matching CatalogTools' BookCandidate schema with compact validation.
         */
        private record BookPayload(
                String isbn,
                String title,
                String author,
                @Nullable Double price,
                String publisher) {

            BookPayload {
                if (!StringUtils.hasText(isbn) || !StringUtils.hasText(title)
                    || !StringUtils.hasText(author) || !StringUtils.hasText(publisher)) {
                    throw new IllegalArgumentException("Catalog book item is missing required text fields.");
                }
                isbn = isbn.strip();
                title = title.strip();
                author = author.strip();
                publisher = publisher.strip();
            }

            BookChoice toBookChoice() {
                return new BookChoice(UUID.randomUUID(), isbn, title, author, price, publisher);
            }
        }
    }
}
