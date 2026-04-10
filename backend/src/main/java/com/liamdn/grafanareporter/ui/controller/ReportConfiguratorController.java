package com.liamdn.grafanareporter.ui.controller;

import com.liamdn.grafanareporter.dto.PanelSelection;
import com.liamdn.grafanareporter.dto.ReportGenerationRequest;
import com.liamdn.grafanareporter.model.ThresholdConfig;
import com.liamdn.grafanareporter.model.TimeRange;
import com.liamdn.grafanareporter.service.ReportResult;
import com.liamdn.grafanareporter.service.ReportService;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Controller for the report configurator view.
 * Maintains the list of selected panels, allows threshold configuration,
 * and triggers report generation.
 */
@Component
public class ReportConfiguratorController {

    private static final Logger log = LoggerFactory.getLogger(ReportConfiguratorController.class);

    private static final int MAX_PANELS = 50;
    private static final int MAX_DASHBOARDS = 10;

    private final ReportService reportService;
    private final ConnectionSelectorController connectionSelectorController;
    private final ApplicationContext applicationContext;

    private final ObservableList<PanelSelectionRow> panelSelections = FXCollections.observableArrayList();

    @FXML
    private TextField reportTitleField;

    @FXML
    private TableView<PanelSelectionRow> selectedPanelsTable;

    @FXML
    private TableColumn<PanelSelectionRow, String> dashboardColumn;

    @FXML
    private TableColumn<PanelSelectionRow, String> panelTitleColumn;

    @FXML
    private TableColumn<PanelSelectionRow, String> thresholdStrategyColumn;

    @FXML
    private TableColumn<PanelSelectionRow, Void> removeColumn;

    @FXML
    private Node thresholdEditor;

    @FXML
    private ThresholdEditorController thresholdEditorController;

    @FXML
    private Node timeRangePicker;

    @FXML
    private TimeRangePickerController timeRangePickerController;

    @FXML
    private Button generateReportButton;

    @FXML
    private ProgressIndicator progressIndicator;

    @FXML
    private Label statusLabel;

    // Time range — will be set by TimeRangePickerController (Task 17)
    private TimeRange currentTimeRange;

    // Last generated HTML — available for ReportViewerController (Task 18)
    private String lastGeneratedHtml;

    // Reference to PanelListController — set externally after FXML load
    private PanelListController panelListController;

    public ReportConfiguratorController(ReportService reportService,
                                        ConnectionSelectorController connectionSelectorController,
                                        ApplicationContext applicationContext) {
        this.reportService = reportService;
        this.connectionSelectorController = connectionSelectorController;
        this.applicationContext = applicationContext;
    }

    @FXML
    public void initialize() {
        selectedPanelsTable.setItems(panelSelections);

        // Dashboard column
        dashboardColumn.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getDashboardTitle()));

        // Panel title column
        panelTitleColumn.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getPanelTitle()));

        // Threshold strategy column
        thresholdStrategyColumn.setCellValueFactory(cellData -> {
            ThresholdConfig tc = cellData.getValue().getThresholdConfig();
            String display = (tc == null || tc.getType() == null) ? "None" : tc.getType();
            return new SimpleStringProperty(display);
        });

        // Remove button column
        removeColumn.setCellFactory(col -> new TableCell<PanelSelectionRow, Void>() {
            private final Button removeBtn = new Button("Remove");
            {
                removeBtn.setOnAction(event -> {
                    PanelSelectionRow row = getTableView().getItems().get(getIndex());
                    panelSelections.remove(row);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : removeBtn);
            }
        });

        // Disable generate button when no panels selected or limits exceeded
        BooleanBinding limitsExceeded = Bindings.createBooleanBinding(() -> {
            int panelCount = panelSelections.size();
            long dashboardCount = panelSelections.stream()
                    .map(PanelSelectionRow::getDashboardUid)
                    .distinct()
                    .count();
            return panelCount > MAX_PANELS || dashboardCount > MAX_DASHBOARDS;
        }, panelSelections);

        generateReportButton.disableProperty().bind(
                Bindings.isEmpty(panelSelections).or(limitsExceeded)
        );

        // Show warning when limits are exceeded
        panelSelections.addListener((ListChangeListener<PanelSelectionRow>) change -> {
            int panelCount = panelSelections.size();
            long dashboardCount = panelSelections.stream()
                    .map(PanelSelectionRow::getDashboardUid)
                    .distinct()
                    .count();
            if (panelCount > MAX_PANELS) {
                AlertHelper.showAlert(Alert.AlertType.WARNING, "Panel Limit Exceeded",
                        "Maximum of " + MAX_PANELS + " panels allowed. Currently selected: " + panelCount + ".");
            } else if (dashboardCount > MAX_DASHBOARDS) {
                AlertHelper.showAlert(Alert.AlertType.WARNING, "Dashboard Limit Exceeded",
                        "Maximum of " + MAX_DASHBOARDS + " dashboards allowed. Currently selected: " + dashboardCount + ".");
            }
        });

        // When a panel is selected in the table, show its threshold in the editor
        selectedPanelsTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (thresholdEditorController != null) {
                thresholdEditorController.setPanelSelectionRow(newVal);
            }
        });

        // Wire up the time range picker controller
        if (timeRangePickerController != null) {
            timeRangePickerController.setReportConfiguratorController(this);
        }
    }

    /**
     * Called by the parent controller or DashboardBrowserController to wire up
     * the PanelListController's selected panels list.
     */
    public void bindPanelListController(PanelListController panelListController) {
        this.panelListController = panelListController;
        panelListController.getSelectedPanels().addListener((ListChangeListener<PanelListController.SelectedPanel>) change -> {
            while (change.next()) {
                if (change.wasAdded()) {
                    for (PanelListController.SelectedPanel sp : change.getAddedSubList()) {
                        // Avoid duplicates
                        boolean exists = panelSelections.stream().anyMatch(ps ->
                                ps.getDashboardUid().equals(sp.getDashboardUid())
                                        && ps.getPanelId() == sp.getPanel().getId());
                        if (!exists) {
                            panelSelections.add(new PanelSelectionRow(
                                    sp.getDashboardUid(),
                                    sp.getDashboardTitle(),
                                    sp.getPanel().getId(),
                                    sp.getPanel().getTitle(),
                                    sp.getPanel().getType(),
                                    null
                            ));
                        }
                    }
                }
                if (change.wasRemoved()) {
                    for (PanelListController.SelectedPanel sp : change.getRemoved()) {
                        panelSelections.removeIf(ps ->
                                ps.getDashboardUid().equals(sp.getDashboardUid())
                                        && ps.getPanelId() == sp.getPanel().getId());
                    }
                }
            }
        });
    }

    /**
     * Set the current time range (called by TimeRangePickerController).
     */
    public void setTimeRange(TimeRange timeRange) {
        this.currentTimeRange = timeRange;
    }

    /**
     * Returns the last generated HTML content for the ReportViewerController.
     */
    public String getLastGeneratedHtml() {
        return lastGeneratedHtml;
    }

    public ObservableList<PanelSelectionRow> getPanelSelections() {
        return panelSelections;
    }

    @FXML
    private void onGenerateReport() {
        String title = reportTitleField.getText();
        if (title == null || title.isBlank()) {
            title = "Grafana Report";
        }

        String connectionName = connectionSelectorController.getSelectedConnectionName();
        if (connectionName == null || connectionName.isBlank()) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, "No Connection", "Please select a Grafana connection first.");
            return;
        }

        if (panelSelections.isEmpty()) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, "No Panels", "Please select at least one panel for the report.");
            return;
        }

        // Build PanelSelection DTOs
        List<PanelSelection> panels = panelSelections.stream()
                .map(row -> new PanelSelection(row.getDashboardUid(), row.getPanelId(), row.getThresholdConfig()))
                .collect(Collectors.toList());

        // Use current time range or default to last 1 hour
        TimeRange timeRange = currentTimeRange;
        if (timeRange == null) {
            Instant now = Instant.now();
            timeRange = new TimeRange(now.minusSeconds(3600), now);
        }

        ReportGenerationRequest request = new ReportGenerationRequest(title, connectionName, panels, timeRange);

        // Show progress, disable button
        progressIndicator.setVisible(true);
        generateReportButton.setDisable(true);
        statusLabel.setText("Generating report...");

        Task<ReportResult> task = new Task<>() {
            @Override
            protected ReportResult call() {
                return reportService.generateReport(request);
            }
        };

        task.setOnSucceeded(event -> {
            ReportResult result = task.getValue();
            lastGeneratedHtml = result.getHtmlContent();
            progressIndicator.setVisible(false);
            generateReportButton.setDisable(false);
            statusLabel.setText("Report generated successfully (ID: " + result.getReportId() + ")");
            log.info("Report generated: {}", result.getReportId());
            openReportViewer(result.getHtmlContent(), result.getReportId());
        });

        task.setOnFailed(event -> {
            Throwable ex = task.getException();
            log.error("Report generation failed", ex);
            Platform.runLater(() -> {
                progressIndicator.setVisible(false);
                generateReportButton.setDisable(false);
                statusLabel.setText("Report generation failed");
                AlertHelper.showExceptionAlert(ex);
            });
        });

        new Thread(task, "report-generator").start();
    }

    /**
     * Opens a report viewer popup window displaying the given HTML content.
     */
    private void openReportViewer(String htmlContent, String reportId) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/report-viewer.fxml"));
            loader.setControllerFactory(applicationContext::getBean);
            Parent root = loader.load();

            ReportViewerController viewerController = loader.getController();
            viewerController.loadHtmlContent(htmlContent, reportId);

            Stage viewerStage = new Stage();
            viewerStage.setTitle("Report Viewer — " + (reportId != null ? reportId : "Report"));
            viewerStage.setScene(new Scene(root, 1000, 700));
            viewerStage.show();
        } catch (Exception e) {
            log.error("Failed to open report viewer", e);
            AlertHelper.showAlert(Alert.AlertType.ERROR, "Viewer Error", "Could not open the report viewer.");
        }
    }

    /**
     * Represents a panel selected for report inclusion, with its threshold configuration.
     */
    public static class PanelSelectionRow {
        private final String dashboardUid;
        private final String dashboardTitle;
        private final int panelId;
        private final String panelTitle;
        private final String panelType;
        private ThresholdConfig thresholdConfig;

        public PanelSelectionRow(String dashboardUid, String dashboardTitle, int panelId,
                                 String panelTitle, String panelType, ThresholdConfig thresholdConfig) {
            this.dashboardUid = dashboardUid;
            this.dashboardTitle = dashboardTitle;
            this.panelId = panelId;
            this.panelTitle = panelTitle;
            this.panelType = panelType;
            this.thresholdConfig = thresholdConfig;
        }

        public String getDashboardUid() { return dashboardUid; }
        public String getDashboardTitle() { return dashboardTitle; }
        public int getPanelId() { return panelId; }
        public String getPanelTitle() { return panelTitle; }
        public String getPanelType() { return panelType; }
        public ThresholdConfig getThresholdConfig() { return thresholdConfig; }
        public void setThresholdConfig(ThresholdConfig thresholdConfig) { this.thresholdConfig = thresholdConfig; }
    }
}
