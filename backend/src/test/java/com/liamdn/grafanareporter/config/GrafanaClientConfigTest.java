package com.liamdn.grafanareporter.config;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GrafanaClientConfigTest {

    private final GrafanaClientConfig config = new GrafanaClientConfig();

    @Test
    void shouldCreateRestTemplatePerConnection() {
        GrafanaProperties props = createProperties(
                connection("production", "https://grafana.example.com", "token-prod"),
                connection("staging", "https://staging.example.com", "token-staging")
        );

        Map<String, RestTemplate> clients = config.grafanaRestClients(props);

        assertEquals(2, clients.size());
        assertNotNull(clients.get("production"));
        assertNotNull(clients.get("staging"));
    }

    @Test
    void shouldRejectNullConnections() {
        GrafanaProperties props = new GrafanaProperties();
        props.setConnections(null);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> config.grafanaRestClients(props));
        assertTrue(ex.getMessage().contains("At least one Grafana connection"));
    }

    @Test
    void shouldRejectEmptyConnections() {
        GrafanaProperties props = new GrafanaProperties();
        props.setConnections(Collections.emptyList());

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> config.grafanaRestClients(props));
        assertTrue(ex.getMessage().contains("At least one Grafana connection"));
    }

    @Test
    void shouldRejectBlankName() {
        GrafanaProperties props = createProperties(
                connection("", "https://grafana.example.com", "token")
        );

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> config.grafanaRestClients(props));
        assertTrue(ex.getMessage().contains(".name must not be empty"));
    }

    @Test
    void shouldRejectBlankUrl() {
        GrafanaProperties props = createProperties(
                connection("prod", "", "token")
        );

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> config.grafanaRestClients(props));
        assertTrue(ex.getMessage().contains(".url must not be empty"));
    }

    @Test
    void shouldRejectInvalidUrl() {
        GrafanaProperties props = createProperties(
                connection("prod", "not-a-url", "token")
        );

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> config.grafanaRestClients(props));
        assertTrue(ex.getMessage().contains(".url must be a valid HTTP(S) URL"));
    }

    @Test
    void shouldRejectBlankToken() {
        GrafanaProperties props = createProperties(
                connection("prod", "https://grafana.example.com", "")
        );

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> config.grafanaRestClients(props));
        assertTrue(ex.getMessage().contains(".token must not be blank"));
    }

    @Test
    void shouldAcceptHttpUrl() {
        GrafanaProperties props = createProperties(
                connection("local", "http://localhost:3000", "token")
        );

        Map<String, RestTemplate> clients = config.grafanaRestClients(props);
        assertEquals(1, clients.size());
        assertNotNull(clients.get("local"));
    }

    private GrafanaProperties createProperties(GrafanaProperties.GrafanaConnectionConfig... connections) {
        GrafanaProperties props = new GrafanaProperties();
        props.setConnections(Arrays.asList(connections));
        return props;
    }

    private GrafanaProperties.GrafanaConnectionConfig connection(String name, String url, String token) {
        GrafanaProperties.GrafanaConnectionConfig conn = new GrafanaProperties.GrafanaConnectionConfig();
        conn.setName(name);
        conn.setUrl(url);
        conn.setToken(token);
        return conn;
    }
}
