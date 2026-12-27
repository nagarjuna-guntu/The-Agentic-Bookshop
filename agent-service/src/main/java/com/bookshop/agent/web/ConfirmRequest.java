package com.bookshop.agent.web;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ConfirmRequest(
        @NotNull UUID conversationId,
        @NotNull Boolean approved) {
}
