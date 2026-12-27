package com.bookshop.agent.persistence;

import java.util.UUID;

public record BookSelection(
        UUID selectionId,
        String isbn,
        String title,
        String author,
        Double price,
        String publisher,
        int position
) {
}
