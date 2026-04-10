package com.liamdn.grafanareporter.ui.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the AlertHelper utility — focuses on the sanitize method
 * which ensures Grafana tokens are never leaked in error messages.
 * The showExceptionAlert/showAlert methods require a JavaFX runtime
 * and are validated through manual/integration testing.
 */
class AlertHelperTest {

    @Test
    void sanitize_removesGlsaToken() {
        String input = "Error connecting with token glsa_abc123_XYZ to server";
        String result = AlertHelper.sanitize(input);
        assertFalse(result.contains("glsa_abc123_XYZ"));
        assertTrue(result.contains("[REDACTED]"));
    }

    @Test
    void sanitize_removesBearerToken() {
        String input = "Authorization failed: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig";
        String result = AlertHelper.sanitize(input);
        assertFalse(result.contains("eyJhbGciOiJIUzI1NiJ9"));
        assertTrue(result.contains("Bearer [REDACTED]"));
    }

    @Test
    void sanitize_handlesNullMessage() {
        assertEquals("An error occurred", AlertHelper.sanitize(null));
    }

    @Test
    void sanitize_preservesNormalMessage() {
        String input = "Connection timed out after 30 seconds";
        assertEquals(input, AlertHelper.sanitize(input));
    }

    @Test
    void sanitize_removesMultipleTokens() {
        String input = "Tried glsa_token1_abc then glsa_token2_def";
        String result = AlertHelper.sanitize(input);
        assertFalse(result.contains("glsa_token1_abc"));
        assertFalse(result.contains("glsa_token2_def"));
    }
}
