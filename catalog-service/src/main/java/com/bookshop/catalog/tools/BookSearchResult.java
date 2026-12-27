package com.bookshop.catalog.tools;

import java.util.List;

public record BookSearchResult(List<BookCandidate> books) {
    public BookSearchResult {
        books = books == null ? List.of() : List.copyOf(books);
    }
}
