package com.bookshop.edge.web;

import com.bookshop.edge.ordersummary.OrderSummaryResponse;
import com.bookshop.edge.ordersummary.OrderSummaryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/order-summaries")
public class OrderSummaryController {

    private final OrderSummaryService orderSummaryService;

    public OrderSummaryController(OrderSummaryService orderSummaryService) {
        this.orderSummaryService = orderSummaryService;
    }

    @GetMapping("/{orderId}")
    public Mono<OrderSummaryResponse> getOrderSummary(@PathVariable Long orderId) {
        return orderSummaryService.getOrderSummary(orderId);
    }
}
