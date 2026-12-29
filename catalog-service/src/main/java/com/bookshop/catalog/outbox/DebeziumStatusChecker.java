package com.bookshop.catalog.outbox;

import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
@Slf4j
public class DebeziumStatusChecker {
    private static final String RUNNING = "RUNNING";
    private final RestClient restClient;
    private final OutboxCleanupProperties properties;

    public DebeziumStatusChecker(RestClient.Builder builder, OutboxCleanupProperties properties) {
        this.restClient = builder.build();
        this.properties = properties;
    }

    public boolean isConnectorRunning() {
        try {
            ConnectorStatusResponse response = restClient.get()
                    .uri(properties.connectorStatusUrl())
                    .retrieve()
                    .body(ConnectorStatusResponse.class);

            if (response == null) {
                log.warn("Kafka Connect returned empty status response for {}",
                        properties.connectorStatusUrl());
                return false;
            }

            var running = response.isHealthy();
            if (!running) {
                log.warn("Connector is not fully RUNNING: connector={}, tasks={}",
                        response.connector(), response.tasks());
            }
            return running;
        } catch (Exception ex) {
            log.warn("Skipping outbox cleanup because Kafka Connect status check failed: {}", ex.getMessage());
            return false;
        }
    }

    private record ConnectorStatusResponse(@Nullable ConnectorState connector,
                                           @Nullable List<TaskState> tasks) {
        boolean isHealthy() {
            boolean connectorUp = connector != null && connector.isRunning();
            boolean tasksUp = tasks != null && !tasks.isEmpty() && tasks.stream()
                    .allMatch(TaskState::isRunning);
            return connectorUp && tasksUp;
        }
    }

    private record ConnectorState(@Nullable String state) {
        boolean isRunning() {
            return RUNNING.equalsIgnoreCase(state);
        }
    }

    private record TaskState(int id, @Nullable String state) {
        boolean isRunning() {
            return RUNNING.equalsIgnoreCase(state);
        }
    }
}
