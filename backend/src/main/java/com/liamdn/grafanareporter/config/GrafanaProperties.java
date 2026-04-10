package com.liamdn.grafanareporter.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("grafana")
public class GrafanaProperties {

    private List<GrafanaConnectionConfig> connections;

    public List<GrafanaConnectionConfig> getConnections() {
        return connections;
    }

    public void setConnections(List<GrafanaConnectionConfig> connections) {
        this.connections = connections;
    }

    public static class GrafanaConnectionConfig {
        private String name;
        private String url;
        private String token;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getToken() {
            return token;
        }

        public void setToken(String token) {
            this.token = token;
        }
    }
}
