package com.liamdn.grafanareporter.controller;

import com.liamdn.grafanareporter.client.GrafanaClient;
import com.liamdn.grafanareporter.model.DashboardDetail;
import com.liamdn.grafanareporter.model.DashboardSummary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/connections/{name}/dashboards")
public class DashboardsController {

    private final GrafanaClient grafanaClient;

    public DashboardsController(GrafanaClient grafanaClient) {
        this.grafanaClient = grafanaClient;
    }

    @GetMapping
    public List<DashboardSummary> searchDashboards(@PathVariable String name) {
        return grafanaClient.searchDashboards(name);
    }

    @GetMapping("/{uid}")
    public DashboardDetail getDashboard(@PathVariable String name, @PathVariable String uid) {
        return grafanaClient.getDashboard(name, uid);
    }
}
