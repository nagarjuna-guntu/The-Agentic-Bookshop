package com.bookshop.agent.application;

import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class ConversationSessionManager {
    private static final String AGENT_NAME = "bookshop-agent";
    private final SessionService sessionService;

    public ConversationSessionManager(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    public String resolveSessionId(UUID requestedConversationId) {
        if (requestedConversationId != null) {
            return requireExistingSession(requestedConversationId);
        }
        String sessionId = UUID.randomUUID().toString();
        sessionService.findOrCreate(CreateSessionRequest.builder()
                        .id(sessionId)
                        .metadata(SessionAttributes.AGENT_NAME, AGENT_NAME)
                .build());
        return sessionId;
    }

    public String requireExistingSession(UUID conversationId) {
        String sessionId = conversationId.toString();
        if (sessionService.findById(sessionId) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found.");
        }
        return sessionId;
    }
}
