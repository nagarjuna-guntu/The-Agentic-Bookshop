package com.bookshop.edge.ordersummary;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.support.WebClientHttpServiceGroupConfigurer;
import org.springframework.web.service.registry.HttpServiceGroup;
import org.springframework.web.service.registry.ImportHttpServices;

@Configuration
@ImportHttpServices(group = "catalog-service", types = CatalogServiceClient.class, clientType = HttpServiceGroup.ClientType.WEB_CLIENT)
@ImportHttpServices(group = "order-service", types = OrderServiceClient.class, clientType = HttpServiceGroup.ClientType.WEB_CLIENT)
public class OrderSummaryClientConfig {

    /**
     * propagate incoming JWT / OAuth2 Authorization token or
     * attach custom ExchangeFilterFunctions to a specific group
     */
    @Bean
    WebClientHttpServiceGroupConfigurer sourceHeaderConfigurer() {
        return groups -> groups.forEachClient(((_, clientBuilder) ->
                 clientBuilder.defaultHeader("X-Source", "edge-gateway")
                ));
    }
}
