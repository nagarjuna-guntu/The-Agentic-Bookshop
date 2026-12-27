package com.bookshop.agent.config;

import org.springaicommunity.session.turn.TurnService;
import org.springframework.ai.session.SessionService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class SessionTurnConfiguration {

    @Bean
    TurnService turnService(SessionService sessionService) {
        return new TurnService(sessionService);
    }
}
