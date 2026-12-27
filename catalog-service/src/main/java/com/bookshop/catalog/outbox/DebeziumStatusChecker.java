package com.bookshop.catalog.outbox;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
@Slf4j
public class DebeziumStatusChecker {
    private final RestClient restClient;
    private final OutboxCleanupProperties properties;

    public DebeziumStatusChecker(RestClient.Builder builder, OutboxCleanupProperties properties) {
        this.restClient = builder.build();
        this.properties = properties;
    }

    public boolean isConnectorRunning() {
        try {
            ConnectorStatus status = restClient.get()
                    .uri(properties.connectorStatusUrl())
                    .retrieve()
                    .body(ConnectorStatus.class);

            if (status == null || status.connector() == null) {
                return false;
            }
            boolean connectorUp = "RUNNING".equalsIgnoreCase(status.connector().state());
            boolean tasksUp = status.tasks() != null && status.tasks().stream()
                    .allMatch(task -> "RUNNING".equalsIgnoreCase(task.state()));

            return connectorUp && tasksUp;
        } catch (Exception ex) {
            log.warn("Skipping outbox cleanup because Kafka Connect status check failed: {}", ex.getMessage());
            return false;
        }
    }
    private record ConnectorStatus(ComponentState connector, List<ComponentState> tasks) {}
    private record ComponentState(String state) {}
}
