package com.bookshop.edge.ordersummary;

import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class CatalogService {
    private final CatalogServiceClient catalogServiceClient;

    public CatalogService(CatalogServiceClient catalogServiceClient) {
        this.catalogServiceClient = catalogServiceClient;
    }

    public Mono<Book> findBookByIsbn(String isbn) {
        return catalogServiceClient.findBookByIsbn(isbn);
    }
}
