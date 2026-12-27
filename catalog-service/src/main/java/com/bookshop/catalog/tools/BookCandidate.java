package com.bookshop.catalog.tools;

public record BookCandidate(
        String isbn,
        String title,
        String author,
        Double price,
        String publisher) {
}
