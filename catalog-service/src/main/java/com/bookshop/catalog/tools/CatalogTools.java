package com.bookshop.catalog.tools;

import com.bookshop.catalog.domain.BookService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

@Component
@Validated
public class CatalogTools {
    private static final int MAX_RESULTS = 5;

    private final BookService bookService;

    public CatalogTools(BookService bookService) {
        this.bookService = bookService;
    }

    @McpTool(
            name = "catalog_search_books",
            description = """
                    Search books by title, author, ISBN, publisher, or natural-language topic.
                    Returns up to five catalog matches and never places an order.
                    """,
            generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false))
    public BookSearchResult searchBooks(
            @NotBlank
            @Size(max = 200)
            @McpToolParam(description = "A book title, author, ISBN, publisher, or topic.", required = true)
                    String query) {

        if (ObjectUtils.isEmpty(query) || query.length() > 200) {
            throw new IllegalArgumentException("query must contain between 1 and 200 characters");
        }

        var books = bookService.search(query.strip()).stream()
                .limit(MAX_RESULTS)
                .map(book -> new BookCandidate(
                        book.isbn(), book.title(), book.author(), book.price(), book.publisher()))
                .toList();
        return new BookSearchResult(books);
    }
}
