package com.bookshop.edge.filter;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

@Component
@NullMarked
@Slf4j
public class TraceHeadersResponseWebFilter implements WebFilter, Ordered {
    private static final String TRACE_HEADER = "traceparent";

    private final Tracer tracer;

    public TraceHeadersResponseWebFilter(Tracer tracer) {
        this.tracer = tracer;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        exchange.getResponse().beforeCommit(() ->
                switch (currentTraceParent()) {
                    case String trace -> {
                        log.info("traceparent - [{}]", trace);
                        exchange.getResponse().getHeaders().add(TRACE_HEADER, trace);
                        yield Mono.empty();
                    }
                    case null -> Mono.empty();
                });
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 1;
    }

    private @Nullable String currentTraceParent() {
        return switch (tracer.currentSpan()) {
            case Span span -> {
                var traceContext = span.context();
                String flags = Boolean.TRUE.equals(traceContext.sampled()) ? "01" : "00";
                yield "00-%s-%s-%s".formatted(traceContext.traceId(), traceContext.spanId(), flags);
            }
            case null -> null;
        };
    }
}
