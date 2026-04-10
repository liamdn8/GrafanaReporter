package com.liamdn.grafanareporter.config;

import java.io.IOException;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.DefaultUriBuilderFactory;

@Configuration
@EnableConfigurationProperties(GrafanaProperties.class)
public class GrafanaClientConfig {

    private static final Logger log = LoggerFactory.getLogger(GrafanaClientConfig.class);

    @Bean
    public Map<String, RestTemplate> grafanaRestClients(GrafanaProperties properties) {
        validate(properties);

        Map<String, RestTemplate> clients = new HashMap<>();
        for (GrafanaProperties.GrafanaConnectionConfig conn : properties.getConnections()) {
            RestTemplate restTemplate = new RestTemplateBuilder()
                    .rootUri(conn.getUrl())
                    .additionalInterceptors(new BearerTokenInterceptor(conn.getToken()))
                    .build();
            restTemplate.setUriTemplateHandler(new DefaultUriBuilderFactory(conn.getUrl()));
            clients.put(conn.getName(), restTemplate);
            log.info("Registered Grafana RestTemplate for connection '{}'", conn.getName());
        }
        return clients;
    }

    private void validate(GrafanaProperties properties) {
        if (properties.getConnections() == null || properties.getConnections().isEmpty()) {
            throw new IllegalStateException(
                    "At least one Grafana connection must be configured under 'grafana.connections'");
        }

        for (int i = 0; i < properties.getConnections().size(); i++) {
            GrafanaProperties.GrafanaConnectionConfig conn = properties.getConnections().get(i);
            String prefix = "grafana.connections[" + i + "]";

            if (conn.getName() == null || conn.getName().isBlank()) {
                throw new IllegalStateException(prefix + ".name must not be empty");
            }
            if (conn.getUrl() == null || conn.getUrl().isBlank()) {
                throw new IllegalStateException(prefix + ".url must not be empty");
            }
            try {
                URI uri = URI.create(conn.getUrl());
                if (uri.getScheme() == null || !uri.getScheme().startsWith("http")) {
                    throw new IllegalStateException(
                            prefix + ".url must be a valid HTTP(S) URL, got: " + conn.getUrl());
                }
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException(
                        prefix + ".url is not a valid URL: " + conn.getUrl(), e);
            }
            if (conn.getToken() == null || conn.getToken().isBlank()) {
                throw new IllegalStateException(prefix + ".token must not be blank");
            }
        }
    }

    private static class BearerTokenInterceptor implements ClientHttpRequestInterceptor {
        private final String token;

        BearerTokenInterceptor(String token) {
            this.token = token;
        }

        @Override
        public ClientHttpResponse intercept(HttpRequest request, byte[] body,
                ClientHttpRequestExecution execution) throws IOException {
            request.getHeaders().setBearerAuth(token);
            return execution.execute(request, body);
        }
    }
}
