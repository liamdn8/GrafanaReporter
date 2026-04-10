package com.liamdn.grafanareporter.ui.controller;

import com.liamdn.grafanareporter.report.PdfRenderer;
import com.liamdn.grafanareporter.service.ReportService;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.web.WebView;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Files;

/**
 * Controller for the report viewer popup window.
 * Displays generated HTML reports in a WebView and provides PDF export.
 */
@Component
public class ReportViewerController {

    private static final Logger log = LoggerFactory.getLogger(ReportViewerController.class);

    private final ReportService reportService;
    private final PdfRenderer pdfRenderer;

    @FXML
    private WebView webView;

    @FXML
    private Label reportInfoLabel;

    @FXML
    private Button downloadPdfButton;

    /** The currently loaded HTML content. */
    private String currentHtmlContent;

    /** The ID of the currently loaded report (may be null for fresh reports). */
    private String currentReportId;

    public ReportViewerController(ReportService reportService, PdfRenderer pdfRenderer) {
        this.reportService = reportService;
        this.pdfRenderer = pdfRenderer;
    }

    @FXML
    public void initialize() {
        // Nothing to initialize — content is loaded via loadHtmlContent or loadReportById
    }

    /**
     * Load HTML content directly (e.g., from a fresh report generation result).
     *
     * @param html     the HTML content to display
     * @param reportId the report ID (used for PDF filename), may be null
     */
    public void loadHtmlContent(String html, String reportId) {
        this.currentHtmlContent = html;
        this.currentReportId = reportId;
        webView.getEngine().loadContent(html);
        downloadPdfButton.setDisable(false);
        reportInfoLabel.setText(reportId != null ? "Report: " + reportId : "Report loaded");
    }

    /**
     * Convenience overload — loads HTML without a report ID.
     */
    public void loadHtmlContent(String html) {
        loadHtmlContent(html, null);
    }

    /**
     * Load a past report by its ID via the ReportService.
     * Fetches the HTML on a background thread and displays it in the WebView.
     *
     * @param reportId the persisted report ID
     */
    public void loadReportById(String reportId) {
        reportInfoLabel.setText("Loading report " + reportId + "...");
        downloadPdfButton.setDisable(true);

        Task<String> task = new Task<>() {
            @Override
            protected String call() {
                return reportService.getReportHtml(reportId);
            }
        };

        task.setOnSucceeded(event -> {
            String html = task.getValue();
            this.currentHtmlContent = html;
            this.currentReportId = reportId;
            webView.getEngine().loadContent(html);
            downloadPdfButton.setDisable(false);
            reportInfoLabel.setText("Report: " + reportId);
            log.info("Loaded report {}", reportId);
        });

        task.setOnFailed(event -> {
            Throwable ex = task.getException();
            log.error("Failed to load report {}", reportId, ex);
            reportInfoLabel.setText("Failed to load report");
            AlertHelper.showExceptionAlert(ex);
        });

        new Thread(task, "report-loader").start();
    }

    @FXML
    private void onDownloadPdf() {
        if (currentHtmlContent == null || currentHtmlContent.isBlank()) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, "No Report", "No report content to export.");
            return;
        }

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Save Report as PDF");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("PDF Files", "*.pdf"));
        String filename = currentReportId != null ? "report-" + currentReportId + ".pdf" : "report.pdf";
        fileChooser.setInitialFileName(filename);

        File file = fileChooser.showSaveDialog(webView.getScene().getWindow());
        if (file == null) {
            return; // User cancelled
        }

        Task<Void> pdfTask = new Task<>() {
            @Override
            protected Void call() throws Exception {
                byte[] pdfBytes = pdfRenderer.renderPdf(currentHtmlContent);
                Files.write(file.toPath(), pdfBytes);
                return null;
            }
        };

        pdfTask.setOnSucceeded(event -> {
            log.info("PDF exported to {}", file.getAbsolutePath());
            AlertHelper.showAlert(Alert.AlertType.INFORMATION, "PDF Saved",
                    "Report saved as PDF to:\n" + file.getAbsolutePath());
        });

        pdfTask.setOnFailed(event -> {
            Throwable ex = pdfTask.getException();
            log.error("PDF export failed", ex);
            AlertHelper.showExceptionAlert(ex);
        });

        new Thread(pdfTask, "pdf-exporter").start();
    }
}
