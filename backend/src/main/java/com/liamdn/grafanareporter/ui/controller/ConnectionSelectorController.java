package com.liamdn.grafanareporter.ui.controller;

import com.liamdn.grafanareporter.client.GrafanaClient;
import com.liamdn.grafanareporter.dto.ConnectionStatusResponse;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class ConnectionSelectorController {

    private static final Logger log = LoggerFactory.getLogger(ConnectionSelectorController.class);

    private final GrafanaClient grafanaClient;

    private final ReadOnlyStringWrapper selectedConnectionName = new ReadOnlyStringWrapper();
    private final Map<String, Boolean> healthMap = new HashMap<>();

    @FXML
    private ComboBox<String> connectionComboBox;

    @FXML
    private Circle healthIndicator;

    @FXML
    private Label statusLabel;

    public ConnectionSelectorController(GrafanaClient grafanaClient) {
        this.grafanaClient = grafanaClient;
    }

    @FXML
    public void initialize() {
        // Set indicator to gray (unknown) initially
        healthIndicator.setFill(Color.GRAY);

        // Listen for selection changes
        connectionComboBox.valueProperty().addListener((obs, oldVal, newVal) -> {
            selectedConnectionName.set(newVal);
            updateHealthIndicator(newVal);
        });

        // Load connections on a background thread
        loadConnections();
    }

    /**
     * Observable property for the currently selected connection name.
     * Other controllers can listen on this to react to connection changes.
     */
    public ReadOnlyStringProperty selectedConnectionNameProperty() {
        return selectedConnectionName.getReadOnlyProperty();
    }

    public String getSelectedConnectionName() {
        return selectedConnectionName.get();
    }

    /**
     * Refresh the connection list and health statuses from Grafana.
     */
    public void refresh() {
        loadConnections();
    }

    private void loadConnections() {
        Task<List<ConnectionStatusResponse>> task = new Task<>() {
            @Override
            protected List<ConnectionStatusResponse> call() {
                return grafanaClient.getConnectionStatuses();
            }
        };

        task.setOnSucceeded(event -> {
            List<ConnectionStatusResponse> statuses = task.getValue();
            healthMap.clear();
            connectionComboBox.getItems().clear();

            for (ConnectionStatusResponse status : statuses) {
                connectionComboBox.getItems().add(status.getName());
                healthMap.put(status.getName(), status.isHealthy());
            }

            // Auto-select the first connection if available
            if (!connectionComboBox.getItems().isEmpty()) {
                connectionComboBox.getSelectionModel().selectFirst();
            }
        });

        task.setOnFailed(event -> {
            Throwable ex = task.getException();
            log.error("Failed to load Grafana connections", ex);
            Platform.runLater(() -> {
                statusLabel.setText("Failed to load connections");
                healthIndicator.setFill(Color.GRAY);
                AlertHelper.showExceptionAlert(ex);
            });
        });

        new Thread(task, "connection-loader").start();
    }

    private void updateHealthIndicator(String connectionName) {
        if (connectionName == null) {
            healthIndicator.setFill(Color.GRAY);
            statusLabel.setText("");
            return;
        }

        Boolean healthy = healthMap.get(connectionName);
        if (healthy == null) {
            healthIndicator.setFill(Color.GRAY);
            statusLabel.setText("Unknown");
        } else if (healthy) {
            healthIndicator.setFill(Color.LIMEGREEN);
            statusLabel.setText("Healthy");
        } else {
            healthIndicator.setFill(Color.RED);
            statusLabel.setText("Unhealthy");
        }
    }
}
