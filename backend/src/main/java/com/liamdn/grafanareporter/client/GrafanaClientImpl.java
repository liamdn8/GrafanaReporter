package com.liamdn.grafanareporter.client;

import com.liamdn.grafanareporter.config.GrafanaProperties;
import com.liamdn.grafanareporter.dto.ConnectionStatusResponse;
import com.liamdn.grafanareporter.exception.GrafanaAuthException;
import com.liamdn.grafanareporter.exception.GrafanaDashboardException;
import com.liamdn.grafanareporter.model.DashboardDetail;
import com.liamdn.grafanareporter.model.DashboardSummary;
import com.liamdn.grafanareporter.model.Panel;
import com.liamdn.grafanareporter.model.PanelData;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class GrafanaClientImpl implements GrafanaClient {

    private static final Logger log = LoggerFactory.getLogger(GrafanaClientImpl.class);

    private static final Set<String> SUPPORTED_PANEL_TYPES = Set.of(
            "graph", "timeseries", "stat", "gauge", "bargauge", "table", "text", "piechart"
    );

    private final Map<String, RestTemplate> grafanaRestClients;
    private final GrafanaProperties grafanaProperties;

    public GrafanaClientImpl(Map<String, RestTemplate> grafanaRestClients,
                             GrafanaProperties grafanaProperties) {
        this.grafanaRestClients = grafanaRestClients;
        this.grafanaProperties = grafanaProperties;
    }

    @Override
    public List<ConnectionStatusResponse> getConnectionStatuses() {
        List<ConnectionStatusResponse> statuses = new ArrayList<>();
        for (GrafanaProperties.GrafanaConnectionConfig conn : grafanaProperties.getConnections()) {
            String name = conn.getName();
            String url = conn.getUrl();
            RestTemplate restTemplate = grafanaRestClients.get(name);
            if (restTemplate == null) {
                statuses.add(new ConnectionStatusResponse(name, url, false, "No RestTemplate configured"));
                continue;
            }
            try {
                ResponseEntity<Map> response = restTemplate.getForEntity("/api/health", Map.class);
                if (response.getStatusCode().is2xxSuccessful()) {
                    statuses.add(new ConnectionStatusResponse(name, url, true, null));
                } else {
                    String msg = "Health check returned HTTP " + response.getStatusCodeValue();
                    log.warn("Grafana connection '{}': {}", name, msg);
                    statuses.add(new ConnectionStatusResponse(name, url, false, msg));
                }
            } catch (RestClientException e) {
                String msg = "Health check failed: " + e.getMessage();
                log.warn("Grafana connection '{}': {}", name, msg);
                statuses.add(new ConnectionStatusResponse(name, url, false, msg));
            }
        }
        return statuses;
    }

    @Override
    public List<DashboardSummary> searchDashboards(String connectionName) {
        String endpoint = "/api/search?type=dash-db";
        RestTemplate restTemplate = getRestTemplate(connectionName);
        try {
            ResponseEntity<List> response = restTemplate.getForEntity(endpoint, List.class);
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new GrafanaDashboardException(connectionName, endpoint, response.getStatusCodeValue());
            }
            List<Map<String, Object>> body = response.getBody();
            if (body == null || body.isEmpty()) {
                return Collections.emptyList();
            }
            List<DashboardSummary> summaries = new ArrayList<>();
            for (Map<String, Object> item : body) {
                DashboardSummary summary = new DashboardSummary();
                summary.setUid((String) item.get("uid"));
                summary.setTitle((String) item.get("title"));
                summary.setFolderName((String) item.get("folderTitle"));
                Object tags = item.get("tags");
                if (tags instanceof List) {
                    summary.setTags((List<String>) tags);
                } else {
                    summary.setTags(Collections.emptyList());
                }
                summaries.add(summary);
            }
            return summaries;
        } catch (HttpClientErrorException e) {
            handleHttpClientError(connectionName, endpoint, e);
            throw new GrafanaDashboardException(connectionName, endpoint, e.getRawStatusCode(), e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public DashboardDetail getDashboard(String connectionName, String dashboardUid) {
        String endpoint = "/api/dashboards/uid/" + dashboardUid;
        RestTemplate restTemplate = getRestTemplate(connectionName);
        try {
            ResponseEntity<Map> response = restTemplate.getForEntity(endpoint, Map.class);
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new GrafanaDashboardException(connectionName, endpoint, response.getStatusCodeValue());
            }
            Map<String, Object> body = response.getBody();
            if (body == null) {
                throw new GrafanaDashboardException(connectionName, endpoint, 200);
            }

            Map<String, Object> dashboard = (Map<String, Object>) body.get("dashboard");
            if (dashboard == null) {
                throw new GrafanaDashboardException(connectionName, endpoint, 200);
            }

            String uid = (String) dashboard.get("uid");
            String title = (String) dashboard.get("title");
            List<Map<String, Object>> rawPanels = (List<Map<String, Object>>) dashboard.get("panels");

            List<Panel> panels = flattenAndMapPanels(rawPanels);

            return new DashboardDetail(uid, title, panels);
        } catch (HttpClientErrorException e) {
            handleHttpClientError(connectionName, endpoint, e);
            throw new GrafanaDashboardException(connectionName, endpoint, e.getRawStatusCode(), e);
        }
    }

    @Override
    public PanelData queryPanelData(String connectionName, PanelDataRequest request) {
        String endpoint = "/api/datasources/proxy/1/api/v1/query";
        RestTemplate restTemplate = getRestTemplate(connectionName);

        // Build query parameters for the datasource proxy
        String queryUrl = String.format(
                "/api/ds/query?ds_type=%s&panelId=%d",
                request.getDatasourceType() != null ? request.getDatasourceType() : "prometheus",
                request.getPanelId()
        );

        try {
            ResponseEntity<Map> response = restTemplate.getForEntity(queryUrl, Map.class);
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new GrafanaDashboardException(connectionName, queryUrl, response.getStatusCodeValue());
            }

            Map<String, Object> body = response.getBody();
            PanelData panelData = new PanelData();
            panelData.setPanelId(request.getPanelId());

            if (body != null) {
                panelData.setRawValue(body.get("data"));
            }

            return panelData;
        } catch (HttpClientErrorException e) {
            handleHttpClientError(connectionName, queryUrl, e);
            throw new GrafanaDashboardException(connectionName, queryUrl, e.getRawStatusCode(), e);
        }
    }

    // --- Private helpers ---

    private RestTemplate getRestTemplate(String connectionName) {
        RestTemplate restTemplate = grafanaRestClients.get(connectionName);
        if (restTemplate == null) {
            throw new IllegalArgumentException("Unknown Grafana connection: " + connectionName);
        }
        return restTemplate;
    }

    private void handleHttpClientError(String connectionName, String endpoint, HttpClientErrorException e) {
        int status = e.getRawStatusCode();
        if (status == HttpStatus.UNAUTHORIZED.value() || status == HttpStatus.FORBIDDEN.value()) {
            log.warn("Grafana authentication failed for connection '{}' at endpoint '{}' (HTTP {})",
                    connectionName, endpoint, status);
            throw new GrafanaAuthException(connectionName, endpoint, status);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Panel> flattenAndMapPanels(List<Map<String, Object>> rawPanels) {
        if (rawPanels == null || rawPanels.isEmpty()) {
            return Collections.emptyList();
        }
        List<Panel> panels = new ArrayList<>();
        for (Map<String, Object> rawPanel : rawPanels) {
            String type = (String) rawPanel.get("type");

            // Row panels contain nested panels — flatten them
            if ("row".equals(type)) {
                List<Map<String, Object>> nestedPanels =
                        (List<Map<String, Object>>) rawPanel.get("panels");
                if (nestedPanels != null) {
                    for (Map<String, Object> nested : nestedPanels) {
                        panels.add(mapToPanel(nested));
                    }
                }
                continue;
            }

            panels.add(mapToPanel(rawPanel));
        }
        return panels;
    }

    private Panel mapToPanel(Map<String, Object> rawPanel) {
        int id = rawPanel.get("id") instanceof Number ? ((Number) rawPanel.get("id")).intValue() : 0;
        String title = (String) rawPanel.get("title");
        String type = (String) rawPanel.get("type");
        String description = (String) rawPanel.get("description");
        boolean supported = SUPPORTED_PANEL_TYPES.contains(type);
        return new Panel(id, title, type, description, supported);
    }
}
