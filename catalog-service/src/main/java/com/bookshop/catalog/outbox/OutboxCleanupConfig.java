package com.bookshop.catalog.outbox;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

@Configuration
@EnableScheduling
@EnableResilientMethods
@EnableConfigurationProperties(OutboxCleanupProperties.class)
public class OutboxCleanupConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
