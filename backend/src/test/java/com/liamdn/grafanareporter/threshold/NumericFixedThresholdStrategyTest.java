package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.NumericFixedConfig;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.ThresholdConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class NumericFixedThresholdStrategyTest {

    private NumericFixedThresholdStrategy strategy;
    private ReportContext context;

    @BeforeEach
    void setUp() {
        strategy = new NumericFixedThresholdStrategy();
        context = new ReportContext(new HashMap<>());
    }

    @Test
    void strategyType_returnsNumericFixed() {
        assertEquals("NUMERIC_FIXED", strategy.strategyType());
    }

    // --- GT operator ---

    @Test
    void evaluate_GT_valueAboveThreshold_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate(95.0, 90.0, "GT"));
    }

    @Test
    void evaluate_GT_valueEqualToThreshold_returnsFail() {
        assertEquals(ChecklistStatus.FAIL, evaluate(90.0, 90.0, "GT"));
    }

    @Test
    void evaluate_GT_valueBelowThreshold_returnsFail() {
        assertEquals(ChecklistStatus.FAIL, evaluate(85.0, 90.0, "GT"));
    }

    // --- LT operator ---

    @Test
    void evaluate_LT_valueBelowThreshold_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate(85.0, 90.0, "LT"));
    }

    @Test
    void evaluate_LT_valueEqualToThreshold_returnsFail() {
        assertEquals(ChecklistStatus.FAIL, evaluate(90.0, 90.0, "LT"));
    }

    // --- EQ operator ---

    @Test
    void evaluate_EQ_valueEqualsThreshold_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate(90.0, 90.0, "EQ"));
    }

    @Test
    void evaluate_EQ_valueNotEqualsThreshold_returnsFail() {
        assertEquals(ChecklistStatus.FAIL, evaluate(91.0, 90.0, "EQ"));
    }

    // --- NEQ operator ---

    @Test
    void evaluate_NEQ_valueDiffersFromThreshold_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate(91.0, 90.0, "NEQ"));
    }

    @Test
    void evaluate_NEQ_valueEqualsThreshold_returnsFail() {
        assertEquals(ChecklistStatus.FAIL, evaluate(90.0, 90.0, "NEQ"));
    }

    // --- GTE operator ---

    @Test
    void evaluate_GTE_valueAboveThreshold_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate(95.0, 90.0, "GTE"));
    }

    @Test
    void evaluate_GTE_valueEqualToThreshold_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate(90.0, 90.0, "GTE"));
    }

    @Test
    void evaluate_GTE_valueBelowThreshold_returnsFail() {
        assertEquals(ChecklistStatus.FAIL, evaluate(85.0, 90.0, "GTE"));
    }

    // --- LTE operator ---

    @Test
    void evaluate_LTE_valueBelowThreshold_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate(85.0, 90.0, "LTE"));
    }

    @Test
    void evaluate_LTE_valueEqualToThreshold_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluate(90.0, 90.0, "LTE"));
    }

    @Test
    void evaluate_LTE_valueAboveThreshold_returnsFail() {
        assertEquals(ChecklistStatus.FAIL, evaluate(95.0, 90.0, "LTE"));
    }

    // --- String rawValue parsing ---

    @Test
    void evaluate_stringRawValue_parsedAsDouble() {
        PanelData panelData = new PanelData(1, "stat", "95.5", null, null);
        ThresholdConfig config = buildConfig(90.0, "GT");

        assertEquals(ChecklistStatus.PASS, strategy.evaluate(panelData, config, context));
    }

    // --- Integer rawValue ---

    @Test
    void evaluate_integerRawValue_parsedAsDouble() {
        PanelData panelData = new PanelData(1, "stat", 95, null, null);
        ThresholdConfig config = buildConfig(90.0, "GT");

        assertEquals(ChecklistStatus.PASS, strategy.evaluate(panelData, config, context));
    }

    // --- MANUAL_REVIEW cases ---

    @Test
    void evaluate_nullRawValue_returnsManualReview() {
        PanelData panelData = new PanelData(1, "stat", null, null, null);
        ThresholdConfig config = buildConfig(90.0, "GT");

        assertEquals(ChecklistStatus.MANUAL_REVIEW, strategy.evaluate(panelData, config, context));
    }

    @Test
    void evaluate_nonNumericString_returnsManualReview() {
        PanelData panelData = new PanelData(1, "stat", "not-a-number", null, null);
        ThresholdConfig config = buildConfig(90.0, "GT");

        assertEquals(ChecklistStatus.MANUAL_REVIEW, strategy.evaluate(panelData, config, context));
    }

    @Test
    void evaluate_nonNumericObject_returnsManualReview() {
        PanelData panelData = new PanelData(1, "stat", new Object(), null, null);
        ThresholdConfig config = buildConfig(90.0, "GT");

        assertEquals(ChecklistStatus.MANUAL_REVIEW, strategy.evaluate(panelData, config, context));
    }

    // --- Unknown operator ---

    @Test
    void evaluate_unknownOperator_throwsIllegalArgumentException() {
        PanelData panelData = new PanelData(1, "stat", 95.0, null, null);
        ThresholdConfig config = buildConfig(90.0, "INVALID");

        assertThrows(IllegalArgumentException.class,
                () -> strategy.evaluate(panelData, config, context));
    }

    // --- Helper methods ---

    private ChecklistStatus evaluate(double value, double threshold, String operator) {
        PanelData panelData = new PanelData(1, "stat", value, null, null);
        ThresholdConfig config = buildConfig(threshold, operator);
        return strategy.evaluate(panelData, config, context);
    }

    private ThresholdConfig buildConfig(double threshold, String operator) {
        NumericFixedConfig numericFixed = new NumericFixedConfig(threshold, operator);
        ThresholdConfig config = new ThresholdConfig();
        config.setType("NUMERIC_FIXED");
        config.setNumericFixed(numericFixed);
        return config;
    }
}
