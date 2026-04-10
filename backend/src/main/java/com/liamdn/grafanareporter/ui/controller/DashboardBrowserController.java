package com.liamdn.grafanareporter.ui.controller;

import com.liamdn.grafanareporter.client.GrafanaClient;
import com.liamdn.grafanareporter.model.DashboardSummary;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DashboardBrowserController {

    private static final Logger log = LoggerFactory.getLogger(DashboardBrowserController.class);

    private final GrafanaClient grafanaClient;
    private final ConnectionSelectorController connectionSelectorController;

    private final ObservableList<DashboardSummary> allDashboards = FXCollections.observableArrayList();
    private FilteredList<DashboardSummary> filteredDashboards;

    @FXML
    private TextField searchField;

    @FXML
    private ListView<DashboardSummary> dashboardListView;

    @FXML
    private Label statusLabel;

    @FXML
    private Node panelList;

    @FXML
    private PanelListController panelListController;

    public DashboardBrowserController(GrafanaClient grafanaClient,
                                      ConnectionSelectorController connectionSelectorController) {
        this.grafanaClient = grafanaClient;
        this.connectionSelectorController = connectionSelectorController;
    }

    @FXML
    public void initialize() {
        // Set up filtered list bound to the search field
        filteredDashboards = new FilteredList<>(allDashboards, d -> true);
        dashboardListView.setItems(filteredDashboards);

        // Custom cell factory to display dashboard title, folder, and tags
        dashboardListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(DashboardSummary item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    String display = item.getTitle();
                    if (item.getFolderName() != null && !item.getFolderName().isBlank()) {
                        display += "  [" + item.getFolderName() + "]";
                    }
                    if (item.getTags() != null && !item.getTags().isEmpty()) {
                        display += "  " + String.join(", ", item.getTags());
                    }
                    setText(display);
                }
            }
        });

        // Filter as user types in the search field
        searchField.textProperty().addListener((obs, oldVal, newVal) -> {
            filteredDashboards.setPredicate(dashboard -> {
                if (newVal == null || newVal.isBlank()) {
                    return true;
                }
                String lowerFilter = newVal.toLowerCase();
                if (dashboard.getTitle() != null && dashboard.getTitle().toLowerCase().contains(lowerFilter)) {
                    return true;
                }
                if (dashboard.getFolderName() != null && dashboard.getFolderName().toLowerCase().contains(lowerFilter)) {
                    return true;
                }
                if (dashboard.getTags() != null) {
                    return dashboard.getTags().stream()
                            .anyMatch(tag -> tag.toLowerCase().contains(lowerFilter));
                }
                return false;
            });
        });

        // On dashboard selection, load panels for that dashboard
        dashboardListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null && panelListController != null) {
                String connectionName = connectionSelectorController.getSelectedConnectionName();
                panelListController.loadPanels(connectionName, newVal.getUid(), newVal.getTitle());
            }
        });

        // Listen for connection changes
        connectionSelectorController.selectedConnectionNameProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null && !newVal.isBlank()) {
                loadDashboards(newVal);
            } else {
                allDashboards.clear();
                statusLabel.setText("");
            }
        });

        // Load dashboards if a connection is already selected
        String currentConnection = connectionSelectorController.getSelectedConnectionName();
        if (currentConnection != null && !currentConnection.isBlank()) {
            loadDashboards(currentConnection);
        }
    }

    /**
     * Returns the PanelListController for wiring with the ReportConfiguratorController.
     */
    public PanelListController getPanelListController() {
        return panelListController;
    }

    private void loadDashboards(String connectionName) {
        statusLabel.setText("Loading dashboards...");
        allDashboards.clear();

        Task<List<DashboardSummary>> task = new Task<>() {
            @Override
            protected List<DashboardSummary> call() {
                return grafanaClient.searchDashboards(connectionName);
            }
        };

        task.setOnSucceeded(event -> {
            List<DashboardSummary> dashboards = task.getValue();
            allDashboards.setAll(dashboards);
            statusLabel.setText(dashboards.size() + " dashboard(s) found");
        });

        task.setOnFailed(event -> {
            Throwable ex = task.getException();
            log.error("Failed to load dashboards for connection: {}", connectionName, ex);
            Platform.runLater(() -> {
                statusLabel.setText("Failed to load dashboards");
                AlertHelper.showExceptionAlert(ex);
            });
        });

        new Thread(task, "dashboard-loader").start();
    }
}
