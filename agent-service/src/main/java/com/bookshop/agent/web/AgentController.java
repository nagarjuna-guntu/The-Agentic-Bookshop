package com.bookshop.agent.web;

import com.bookshop.agent.application.AgentChatService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/books/assistant")
public class AgentController {
    private final AgentChatService agentChatService;

    public AgentController(AgentChatService agentChatService) {
        this.agentChatService = agentChatService;
    }

    @PostMapping("/chat")
    public AgentResponse chat(@Valid @RequestBody ChatRequest request) {
        return agentChatService.chat(request.conversationId(), request.message());
    }

    @PostMapping("/confirm")
    public AgentResponse confirm(@Valid @RequestBody ConfirmRequest request) {
        return agentChatService.confirm(request.conversationId(), request.approved());
    }
}