package com.bookshop.agent.web;

import java.util.UUID;

public record BookChoice(
        UUID selectionId,
        String isbn,
        String title,
        String author,
        Double price,
        String publisher
) {
}
