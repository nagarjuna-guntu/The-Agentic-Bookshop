package com.bookshop.edge.ordersummary;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import reactor.core.publisher.Mono;

@HttpExchange("/books")
public interface CatalogServiceClient {

    @GetExchange("/{isbn}")
    Mono<Book> findBookByIsbn(@PathVariable String isbn);
}
