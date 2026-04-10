package com.liamdn.grafanareporter.ui.controller;

import com.liamdn.grafanareporter.model.ReportMetadata;
import com.liamdn.grafanareporter.service.ReportService;
import javafx.application.Platform;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Controller for the report history view.
 * Displays a paginated table of past reports and allows viewing them.
 */
@Component
public class ReportHistoryController {

    private static final Logger log = LoggerFactory.getLogger(ReportHistoryController.class);
    private static final int PAGE_SIZE = 20;
    private static final DateTimeFormatter TIMESTAMP_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final ReportService reportService;
    private final ApplicationContext applicationContext;

    private int currentPage = 0;
    private int totalPages = 0;

    @FXML
    private TableView<ReportMetadata> reportTable;

    @FXML
    private TableColumn<ReportMetadata, String> titleColumn;

    @FXML
    private TableColumn<ReportMetadata, String> timestampColumn;

    @FXML
    private TableColumn<ReportMetadata, String> timeRangeColumn;

    @FXML
    private TableColumn<ReportMetadata, Number> passCountColumn;

    @FXML
    private TableColumn<ReportMetadata, Number> failCountColumn;

    @FXML
    private TableColumn<ReportMetadata, Number> manualReviewCountColumn;

    @FXML
    private Button previousButton;

    @FXML
    private Button nextButton;

    @FXML
    private Label pageInfoLabel;

    @FXML
    private Label statusLabel;

    public ReportHistoryController(ReportService reportService, ApplicationContext applicationContext) {
        this.reportService = reportService;
        this.applicationContext = applicationContext;
    }

    @FXML
    public void initialize() {
        // Configure table columns
        titleColumn.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getTitle()));

        timestampColumn.setCellValueFactory(cellData -> {
            Instant ts = cellData.getValue().getGeneratedAt();
            return new SimpleStringProperty(ts != null ? TIMESTAMP_FMT.format(ts) : "");
        });

        timeRangeColumn.setCellValueFactory(cellData -> {
            var tr = cellData.getValue().getTimeRange();
            if (tr == null || tr.getFrom() == null || tr.getTo() == null) {
                return new SimpleStringProperty("");
            }
            return new SimpleStringProperty(TIMESTAMP_FMT.format(tr.getFrom()) + " – " + TIMESTAMP_FMT.format(tr.getTo()));
        });

        passCountColumn.setCellValueFactory(cellData ->
                new SimpleIntegerProperty(cellData.getValue().getPassCount()));

        failCountColumn.setCellValueFactory(cellData ->
                new SimpleIntegerProperty(cellData.getValue().getFailCount()));

        manualReviewCountColumn.setCellValueFactory(cellData ->
                new SimpleIntegerProperty(cellData.getValue().getManualReviewCount()));

        // Double-click to view report
        reportTable.setRowFactory(tv -> {
            TableRow<ReportMetadata> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    openReportViewer(row.getItem().getId());
                }
            });
            return row;
        });

        // Initial load
        loadPage(0);
    }

    @FXML
    private void onPrevious() {
        if (currentPage > 0) {
            loadPage(currentPage - 1);
        }
    }

    @FXML
    private void onNext() {
        if (currentPage < totalPages - 1) {
            loadPage(currentPage + 1);
        }
    }

    private void loadPage(int page) {
        statusLabel.setText("Loading...");
        previousButton.setDisable(true);
        nextButton.setDisable(true);

        Task<Page<ReportMetadata>> task = new Task<>() {
            @Override
            protected Page<ReportMetadata> call() {
                return reportService.listReports(
                        PageRequest.of(page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "generatedAt")));
            }
        };

        task.setOnSucceeded(event -> {
            Page<ReportMetadata> result = task.getValue();
            currentPage = result.getNumber();
            totalPages = result.getTotalPages();

            reportTable.setItems(FXCollections.observableArrayList(result.getContent()));

            previousButton.setDisable(currentPage <= 0);
            nextButton.setDisable(currentPage >= totalPages - 1);
            pageInfoLabel.setText("Page " + (currentPage + 1) + " of " + Math.max(totalPages, 1));
            statusLabel.setText(result.getTotalElements() + " report(s) found");
        });

        task.setOnFailed(event -> {
            Throwable ex = task.getException();
            log.error("Failed to load report history", ex);
            Platform.runLater(() -> {
                statusLabel.setText("Failed to load report history");
                previousButton.setDisable(currentPage <= 0);
                nextButton.setDisable(currentPage >= totalPages - 1);
                AlertHelper.showExceptionAlert(ex);
            });
        });

        new Thread(task, "report-history-loader").start();
    }

    /**
     * Opens a report viewer popup window for the given report ID.
     */
    private void openReportViewer(String reportId) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/report-viewer.fxml"));
            loader.setControllerFactory(applicationContext::getBean);
            Parent root = loader.load();

            ReportViewerController viewerController = loader.getController();
            viewerController.loadReportById(reportId);

            Stage viewerStage = new Stage();
            viewerStage.setTitle("Report Viewer — " + reportId);
            viewerStage.setScene(new Scene(root, 1000, 700));
            viewerStage.show();
        } catch (Exception e) {
            log.error("Failed to open report viewer for report {}", reportId, e);
            AlertHelper.showAlert(Alert.AlertType.ERROR, "Viewer Error", "Could not open the report viewer.");
        }
    }
}
