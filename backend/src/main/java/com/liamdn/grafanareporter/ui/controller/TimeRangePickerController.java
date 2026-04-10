package com.liamdn.grafanareporter.ui.controller;

import com.liamdn.grafanareporter.model.TimeRange;
import javafx.fxml.FXML;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

/**
 * Controller for the time range picker view.
 * Provides DatePicker + time TextField controls for start/end,
 * preset buttons, and inline validation.
 */
@Component
public class TimeRangePickerController {

    private static final Logger log = LoggerFactory.getLogger(TimeRangePickerController.class);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    @FXML
    private DatePicker fromDatePicker;

    @FXML
    private TextField fromTimeField;

    @FXML
    private DatePicker toDatePicker;

    @FXML
    private TextField toTimeField;

    @FXML
    private Label validationErrorLabel;

    private ReportConfiguratorController reportConfiguratorController;

    @FXML
    public void initialize() {
        // Listen for changes on all four inputs
        fromDatePicker.valueProperty().addListener((obs, oldVal, newVal) -> onTimeRangeChanged());
        toDatePicker.valueProperty().addListener((obs, oldVal, newVal) -> onTimeRangeChanged());
        fromTimeField.textProperty().addListener((obs, oldVal, newVal) -> onTimeRangeChanged());
        toTimeField.textProperty().addListener((obs, oldVal, newVal) -> onTimeRangeChanged());

        // Default to last 1 hour
        applyPreset(1);
    }

    /**
     * Set the parent controller so we can push TimeRange updates.
     */
    public void setReportConfiguratorController(ReportConfiguratorController controller) {
        this.reportConfiguratorController = controller;
    }

    @FXML
    private void onLast1Hour() {
        applyPreset(1);
    }

    @FXML
    private void onLast6Hours() {
        applyPreset(6);
    }

    @FXML
    private void onLast24Hours() {
        applyPreset(24);
    }

    @FXML
    private void onLast7Days() {
        applyPreset(24 * 7);
    }

    private void applyPreset(int hours) {
        Instant now = Instant.now();
        Instant from = now.minus(hours, ChronoUnit.HOURS);

        LocalDate fromDate = from.atZone(ZoneOffset.UTC).toLocalDate();
        LocalTime fromTime = from.atZone(ZoneOffset.UTC).toLocalTime().truncatedTo(ChronoUnit.MINUTES);
        LocalDate toDate = now.atZone(ZoneOffset.UTC).toLocalDate();
        LocalTime toTime = now.atZone(ZoneOffset.UTC).toLocalTime().truncatedTo(ChronoUnit.MINUTES);

        fromDatePicker.setValue(fromDate);
        fromTimeField.setText(fromTime.format(TIME_FORMAT));
        toDatePicker.setValue(toDate);
        toTimeField.setText(toTime.format(TIME_FORMAT));
    }

    private void onTimeRangeChanged() {
        validationErrorLabel.setText("");

        Instant fromInstant = parseInstant(fromDatePicker, fromTimeField);
        Instant toInstant = parseInstant(toDatePicker, toTimeField);

        if (fromInstant == null || toInstant == null) {
            // Incomplete input — no error shown, just don't update
            return;
        }

        if (!fromInstant.isBefore(toInstant)) {
            validationErrorLabel.setText("Start must be before end");
            return;
        }

        TimeRange timeRange = new TimeRange(fromInstant, toInstant);
        if (reportConfiguratorController != null) {
            reportConfiguratorController.setTimeRange(timeRange);
        }
    }

    private Instant parseInstant(DatePicker datePicker, TextField timeField) {
        LocalDate date = datePicker.getValue();
        if (date == null) {
            return null;
        }

        String timeText = timeField.getText();
        if (timeText == null || timeText.isBlank()) {
            return null;
        }

        try {
            LocalTime time = LocalTime.parse(timeText.trim(), TIME_FORMAT);
            return date.atTime(time).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
