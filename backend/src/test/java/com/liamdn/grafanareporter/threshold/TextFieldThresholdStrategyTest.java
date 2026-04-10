package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.TextFieldConfig;
import com.liamdn.grafanareporter.model.ThresholdConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class TextFieldThresholdStrategyTest {

    private TextFieldThresholdStrategy strategy;
    private ReportContext context;

    @BeforeEach
    void setUp() {
        strategy = new TextFieldThresholdStrategy();
        context = new ReportContext(new HashMap<>());
    }

    @Test
    void strategyType_returnsTextField() {
        assertEquals("TEXT_FIELD", strategy.strategyType());
    }

    // --- EQUALS match type ---

    @Test
    void evaluate_equals_exactMatch_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate("Hello World", "Hello World", "EQUALS"));
    }

    @Test
    void evaluate_equals_noMatch_returnsFail() {
        assertEquals(ChecklistStatus.FAIL, evaluate("Hello World", "hello world", "EQUALS"));
    }

    @Test
    void evaluate_equals_emptyStrings_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate("", "", "EQUALS"));
    }

    // --- CONTAINS match type ---

    @Test
    void evaluate_contains_substringPresent_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate("Hello World", "World", "CONTAINS"));
    }

    @Test
    void evaluate_contains_substringAbsent_returnsFail() {
        assertEquals(ChecklistStatus.FAIL, evaluate("Hello World", "Foo", "CONTAINS"));
    }

    @Test
    void evaluate_contains_fullStringMatch_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate("Hello", "Hello", "CONTAINS"));
    }

    // --- REGEX match type ---

    @Test
    void evaluate_regex_patternMatches_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate("Error: 404 Not Found", "\\d{3}", "REGEX"));
    }

    @Test
    void evaluate_regex_patternDoesNotMatch_returnsFail() {
        assertEquals(ChecklistStatus.FAIL, evaluate("All systems operational", "\\d+", "REGEX"));
    }

    @Test
    void evaluate_regex_invalidPattern_returnsManualReview() {
        assertEquals(ChecklistStatus.MANUAL_REVIEW, evaluate("some text", "[invalid", "REGEX"));
    }

    // --- Null textContent ---

    @Test
    void evaluate_nullTextContent_returnsManualReview() {
        PanelData panelData = new PanelData(1, "text", null, null, null);
        ThresholdConfig config = buildConfig("any", "EQUALS");

        assertEquals(ChecklistStatus.MANUAL_REVIEW, strategy.evaluate(panelData, config, context));
    }

    // --- Unknown match type ---

    @Test
    void evaluate_unknownMatchType_throwsIllegalArgumentException() {
        PanelData panelData = new PanelData(1, "text", null, null, "some text");
        ThresholdConfig config = buildConfig("value", "INVALID");

        assertThrows(IllegalArgumentException.class,
                () -> strategy.evaluate(panelData, config, context));
    }

    // --- Helper methods ---

    private ChecklistStatus evaluate(String textContent, String value, String matchType) {
        PanelData panelData = new PanelData(1, "text", null, null, textContent);
        ThresholdConfig config = buildConfig(value, matchType);
        return strategy.evaluate(panelData, config, context);
    }

    private ThresholdConfig buildConfig(String value, String matchType) {
        TextFieldConfig textField = new TextFieldConfig(value, matchType);
        ThresholdConfig config = new ThresholdConfig();
        config.setType("TEXT_FIELD");
        config.setTextField(textField);
        return config;
    }
}
