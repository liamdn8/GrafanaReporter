package com.liamdn.grafanareporter.ui.controller;

import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.TabPane;
import org.springframework.stereotype.Component;

@Component
public class MainController {

    @FXML
    private TabPane tabPane;

    @FXML
    private Node connectionSelector;

    @FXML
    private ConnectionSelectorController connectionSelectorController;

    @FXML
    private Node dashboardBrowser;

    @FXML
    private DashboardBrowserController dashboardBrowserController;

    @FXML
    private Node reportConfigurator;

    @FXML
    private ReportConfiguratorController reportConfiguratorController;

    @FXML
    private Node reportHistory;

    @FXML
    public void initialize() {
        // Wire the PanelListController from the dashboard browser to the report configurator
        // so that panel selections are synced automatically.
        if (dashboardBrowserController != null && reportConfiguratorController != null) {
            PanelListController panelListController = dashboardBrowserController.getPanelListController();
            if (panelListController != null) {
                reportConfiguratorController.bindPanelListController(panelListController);
            }
        }
    }

    public TabPane getTabPane() {
        return tabPane;
    }

    public ConnectionSelectorController getConnectionSelectorController() {
        return connectionSelectorController;
    }

    /**
     * Programmatically select a tab by index (0=Dashboard, 1=Report, 2=History).
     */
    public void selectTab(int index) {
        if (tabPane != null && index >= 0 && index < tabPane.getTabs().size()) {
            tabPane.getSelectionModel().select(index);
        }
    }
}
