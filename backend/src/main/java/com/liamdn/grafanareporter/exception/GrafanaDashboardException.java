package com.liamdn.grafanareporter.exception;

public class GrafanaDashboardException extends RuntimeException {

    private final String connectionName;
    private final String endpoint;
    private final int statusCode;

    public GrafanaDashboardException(String connectionName, String endpoint, int statusCode) {
        super(String.format("Grafana request failed for connection '%s' at endpoint '%s' (HTTP %d)",
                connectionName, endpoint, statusCode));
        this.connectionName = connectionName;
        this.endpoint = endpoint;
        this.statusCode = statusCode;
    }

    public GrafanaDashboardException(String connectionName, String endpoint, int statusCode, Throwable cause) {
        super(String.format("Grafana request failed for connection '%s' at endpoint '%s' (HTTP %d)",
                connectionName, endpoint, statusCode), cause);
        this.connectionName = connectionName;
        this.endpoint = endpoint;
        this.statusCode = statusCode;
    }

    public String getConnectionName() {
        return connectionName;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
