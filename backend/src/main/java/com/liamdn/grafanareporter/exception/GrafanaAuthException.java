package com.liamdn.grafanareporter.exception;

public class GrafanaAuthException extends RuntimeException {

    private final String connectionName;
    private final String endpoint;
    private final int statusCode;

    public GrafanaAuthException(String connectionName, String endpoint, int statusCode) {
        super(String.format("Grafana authentication failed for connection '%s' at endpoint '%s' (HTTP %d)",
                connectionName, endpoint, statusCode));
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
