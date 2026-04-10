package com.liamdn.grafanareporter.ui.controller;

import com.liamdn.grafanareporter.client.GrafanaClient;
import com.liamdn.grafanareporter.model.DashboardDetail;
import com.liamdn.grafanareporter.model.Panel;
import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.control.cell.CheckBoxTableCell;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Controller for the panel list table within the dashboard browser.
 * Displays panels for a selected dashboard and allows selecting panels for report inclusion.
 */
@Component
public class PanelListController {

    private static final Logger log = LoggerFactory.getLogger(PanelListController.class);

    private final GrafanaClient grafanaClient;

    @FXML
    private TableView<PanelRow> panelTableView;

    @FXML
    private TableColumn<PanelRow, Boolean> selectColumn;

    @FXML
    private TableColumn<PanelRow, String> titleColumn;

    @FXML
    private TableColumn<PanelRow, String> typeColumn;

    @FXML
    private TableColumn<PanelRow, String> supportedColumn;

    @FXML
    private Label panelStatusLabel;

    @FXML
    private Label dashboardTitleLabel;

    private final ObservableList<PanelRow> panelRows = FXCollections.observableArrayList();
    private final ObservableList<SelectedPanel> selectedPanels = FXCollections.observableArrayList();

    private String currentDashboardUid;
    private String currentDashboardTitle;

    public PanelListController(GrafanaClient grafanaClient) {
        this.grafanaClient = grafanaClient;
    }

    @FXML
    public void initialize() {
        panelTableView.setItems(panelRows);
        panelTableView.setEditable(true);

        // Checkbox column for selection
        selectColumn.setCellValueFactory(cellData -> cellData.getValue().selectedProperty());
        selectColumn.setCellFactory(col -> {
            CheckBoxTableCell<PanelRow, Boolean> cell = new CheckBoxTableCell<>(index -> {
                PanelRow row = panelTableView.getItems().get(index);
                if (!row.getPanel().isSupported()) {
                    // Return a non-editable property for unsupported panels
                    return new SimpleBooleanProperty(false);
                }
                return row.selectedProperty();
            });
            // Add tooltip for unsupported panels
            cell.itemProperty().addListener((obs, oldVal, newVal) -> {
                int idx = cell.getIndex();
                if (idx >= 0 && idx < panelRows.size()) {
                    PanelRow row = panelRows.get(idx);
                    if (!row.getPanel().isSupported()) {
                        cell.setTooltip(new Tooltip("Panel type '" + row.getPanel().getType()
                                + "' is not supported for threshold evaluation"));
                    } else {
                        cell.setTooltip(null);
                    }
                }
            });
            return cell;
        });
        selectColumn.setEditable(true);

        // Title column
        titleColumn.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getPanel().getTitle()));

        // Type column
        typeColumn.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getPanel().getType()));

        // Supported column
        supportedColumn.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getPanel().isSupported() ? "Yes" : "No"));
    }

    /**
     * Load panels for the given dashboard on a background thread.
     */
    public void loadPanels(String connectionName, String dashboardUid, String dashboardTitle) {
        this.currentDashboardUid = dashboardUid;
        this.currentDashboardTitle = dashboardTitle;
        panelRows.clear();
        selectedPanels.clear();
        dashboardTitleLabel.setText(dashboardTitle != null ? dashboardTitle : "");
        panelStatusLabel.setText("Loading panels...");

        Task<DashboardDetail> task = new Task<>() {
            @Override
            protected DashboardDetail call() {
                return grafanaClient.getDashboard(connectionName, dashboardUid);
            }
        };

        task.setOnSucceeded(event -> {
            DashboardDetail detail = task.getValue();
            if (detail != null && detail.getPanels() != null) {
                for (Panel panel : detail.getPanels()) {
                    PanelRow row = new PanelRow(panel);
                    // Listen for selection changes
                    row.selectedProperty().addListener((obs, wasSelected, isSelected) -> {
                        SelectedPanel sp = new SelectedPanel(currentDashboardUid, currentDashboardTitle, panel);
                        if (isSelected) {
                            selectedPanels.add(sp);
                        } else {
                            selectedPanels.removeIf(s ->
                                    s.getDashboardUid().equals(currentDashboardUid) && s.getPanel().getId() == panel.getId());
                        }
                    });
                    panelRows.add(row);
                }
                panelStatusLabel.setText(detail.getPanels().size() + " panel(s)");
            } else {
                panelStatusLabel.setText("No panels found");
            }
        });

        task.setOnFailed(event -> {
            Throwable ex = task.getException();
            log.error("Failed to load panels for dashboard: {}", dashboardUid, ex);
            Platform.runLater(() -> {
                panelStatusLabel.setText("Failed to load panels");
                AlertHelper.showExceptionAlert(ex);
            });
        });

        new Thread(task, "panel-loader").start();
    }

    /**
     * Returns the observable list of selected panels.
     * Other controllers (e.g. ReportConfiguratorController) can observe this list.
     */
    public ObservableList<SelectedPanel> getSelectedPanels() {
        return selectedPanels;
    }

    /**
     * Wrapper around Panel that adds a selected boolean property for the checkbox column.
     */
    public static class PanelRow {
        private final Panel panel;
        private final SimpleBooleanProperty selected;

        public PanelRow(Panel panel) {
            this.panel = panel;
            this.selected = new SimpleBooleanProperty(false);
        }

        public Panel getPanel() {
            return panel;
        }

        public SimpleBooleanProperty selectedProperty() {
            return selected;
        }

        public boolean isSelected() {
            return selected.get();
        }

        public void setSelected(boolean selected) {
            this.selected.set(selected);
        }
    }

    /**
     * Represents a panel selected for report inclusion.
     */
    public static class SelectedPanel {
        private final String dashboardUid;
        private final String dashboardTitle;
        private final Panel panel;

        public SelectedPanel(String dashboardUid, String dashboardTitle, Panel panel) {
            this.dashboardUid = dashboardUid;
            this.dashboardTitle = dashboardTitle;
            this.panel = panel;
        }

        public String getDashboardUid() {
            return dashboardUid;
        }

        public String getDashboardTitle() {
            return dashboardTitle;
        }

        public Panel getPanel() {
            return panel;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            SelectedPanel that = (SelectedPanel) o;
            return Objects.equals(dashboardUid, that.dashboardUid) && panel.getId() == that.panel.getId();
        }

        @Override
        public int hashCode() {
            return Objects.hash(dashboardUid, panel.getId());
        }
    }
}
