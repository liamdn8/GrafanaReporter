package com.liamdn.grafanareporter.ui.controller;

import com.liamdn.grafanareporter.exception.GrafanaAuthException;
import com.liamdn.grafanareporter.exception.ReportNotFoundException;
import com.liamdn.grafanareporter.exception.ReportTimeoutException;
import javafx.application.Platform;
import javafx.scene.control.Alert;

import javax.validation.ValidationException;

/**
 * Centralized utility for showing typed error alerts in JavaFX controllers.
 * Maps known exception types to appropriate Alert types and user-friendly messages.
 * Ensures Grafana tokens are never included in any error message shown to the user.
 */
public final class AlertHelper {

    private static final String TOKEN_PATTERN = "glsa_[A-Za-z0-9_]+";
    private static final String BEARER_PATTERN = "Bearer\\s+[A-Za-z0-9_.\\-]+";

    private AlertHelper() {
        // utility class
    }

    /**
     * Shows an appropriate Alert dialog for the given exception.
     * Must be called on the JavaFX Application Thread or will schedule via Platform.runLater.
     */
    public static void showExceptionAlert(Throwable ex) {
        if (Platform.isFxApplicationThread()) {
            doShowExceptionAlert(ex);
        } else {
            Platform.runLater(() -> doShowExceptionAlert(ex));
        }
    }

    private static void doShowExceptionAlert(Throwable ex) {
        if (ex instanceof GrafanaAuthException) {
            showAlert(Alert.AlertType.ERROR, "Authentication Error",
                    "Grafana authentication failed. Check your API token.");
        } else if (ex instanceof ReportTimeoutException) {
            showAlert(Alert.AlertType.ERROR, "Report Timeout",
                    "Report generation exceeded the timeout. Try selecting fewer panels or a shorter time range.");
        } else if (ex instanceof ReportNotFoundException) {
            showAlert(Alert.AlertType.WARNING, "Report Not Found",
                    "The requested report was not found. It may have been deleted or expired.");
        } else if (ex instanceof ValidationException) {
            showAlert(Alert.AlertType.WARNING, "Validation Error",
                    sanitize(ex.getMessage() != null ? ex.getMessage() : "A validation error occurred."));
        } else {
            showAlert(Alert.AlertType.ERROR, "Error",
                    sanitize(ex.getMessage() != null ? ex.getMessage() : "An unexpected error occurred."));
        }
    }

    /**
     * Shows a simple Alert dialog. Must be called on the FX Application Thread.
     */
    public static void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(sanitize(message));
        alert.showAndWait();
    }

    /**
     * Strips any Grafana token patterns from messages to prevent token leakage.
     */
    static String sanitize(String message) {
        if (message == null) {
            return "An error occurred";
        }
        return message.replaceAll(TOKEN_PATTERN, "[REDACTED]")
                .replaceAll(BEARER_PATTERN, "Bearer [REDACTED]");
    }
}
