package com.bookshop.agent.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ChatRequest(UUID conversationId,
                          @NotBlank @Size(max = 4_000) String message) {
}

