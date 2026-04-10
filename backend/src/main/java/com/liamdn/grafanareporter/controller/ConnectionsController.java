package com.liamdn.grafanareporter.controller;

import com.liamdn.grafanareporter.client.GrafanaClient;
import com.liamdn.grafanareporter.dto.ConnectionStatusResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/connections")
public class ConnectionsController {

    private final GrafanaClient grafanaClient;

    public ConnectionsController(GrafanaClient grafanaClient) {
        this.grafanaClient = grafanaClient;
    }

    @GetMapping
    public List<ConnectionStatusResponse> getConnections() {
        return grafanaClient.getConnectionStatuses();
    }
}
