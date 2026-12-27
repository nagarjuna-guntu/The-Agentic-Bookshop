package com.bookshop.agent.config;

import com.bookshop.agent.application.BookSelectionService;
import com.bookshop.agent.application.OrderSubmissionService;
import org.springaicommunity.session.turn.advisor.TurnAdvisors;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientBuilderCustomizer;
import org.springframework.ai.mcp.ToolContextToMcpMetaConverter;
import org.springframework.ai.mcp.modern.client.McpModernToolFilter;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
public class AgentConfiguration {

    @Bean
    ChatClient chatClient(ChatClient.Builder builder) {
        return builder.build();
    }

    @Bean
    McpModernToolFilter bookShopMcpToolFilter() {
        return (connection, tool) -> switch (connection.name()) {
            case "catalog-mcp-server" -> tool.name().equals("catalog_search_books");
            case "order-mcp-server" -> tool.name().equals("orders_place_order");
            default -> false;
        };
    }

    @Bean
    ChatClientBuilderCustomizer bookshopSystemInstructions(
            @Value("classpath:prompts/bookshop-system.st") Resource systemPrompt) throws IOException {
        String prompt = systemPrompt.getContentAsString(StandardCharsets.UTF_8);
        return builder -> builder.defaultSystem(prompt);
    }

    @Bean
    ChatClientBuilderCustomizer catalogMcpTools(ToolCallbackProvider toolCallbackProvider,
                                                JsonMapper jsonMapper,
                                                OrderSubmissionService intentService,
                                                BookSelectionService bookSelectionService) {
        ToolCallbackProvider bookChoiceToolCallbackDecorator = new BookChoiceToolCallbackDecorator(
                toolCallbackProvider, bookSelectionService, jsonMapper);

        ToolCallbackProvider decoratedCallbacks = new OrderToolCallbackDecorator(
                bookChoiceToolCallbackDecorator, intentService, jsonMapper);
        return builder -> builder.defaultTools(decoratedCallbacks);
    }

    @Bean
    ChatClientBuilderCustomizer sessionAndTurnAdvisors(SessionService sessionService, ToolCallingManager toolCallingManager) {
        return builder -> builder.defaultAdvisors(TurnAdvisors.builder(sessionService)
                .toolCallingManager(toolCallingManager)
                .sessionIdInToolContext(true)
                .build());
    }

    @Bean
    ToolContextToMcpMetaConverter toolContextToMcpMetaConverter() {
        ToolContextToMcpMetaConverter defaults = ToolContextToMcpMetaConverter.defaultConverter();
        return toolContext -> {
            Map<String, Object> metadata = new HashMap<>(defaults.convert(toolContext));
            metadata.remove(SessionMemoryAdvisor.SESSION_ID_CONTEXT_KEY);
            return metadata;
        };

    }
}
