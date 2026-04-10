package com.liamdn.grafanareporter.client;

import com.liamdn.grafanareporter.dto.ConnectionStatusResponse;
import com.liamdn.grafanareporter.model.DashboardDetail;
import com.liamdn.grafanareporter.model.DashboardSummary;
import com.liamdn.grafanareporter.model.PanelData;

import java.util.List;

public interface GrafanaClient {

    /**
     * Check health of all configured Grafana connections.
     */
    List<ConnectionStatusResponse> getConnectionStatuses();

    /**
     * Search all dashboards for a given connection.
     */
    List<DashboardSummary> searchDashboards(String connectionName);

    /**
     * Get full dashboard detail including panels (with row-nested panels flattened).
     */
    DashboardDetail getDashboard(String connectionName, String dashboardUid);

    /**
     * Query panel data from a Grafana datasource.
     */
    PanelData queryPanelData(String connectionName, PanelDataRequest request);
}
