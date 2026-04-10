package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.PanelValueRef;
import com.liamdn.grafanareporter.model.RelativeConfig;
import com.liamdn.grafanareporter.model.ThresholdConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RelativeComparisonThresholdStrategyTest {

    private RelativeComparisonThresholdStrategy strategy;

    @BeforeEach
    void setUp() {
        strategy = new RelativeComparisonThresholdStrategy();
    }

    @Test
    void strategyType_returnsRelative() {
        assertEquals("RELATIVE", strategy.strategyType());
    }

    // --- Panel absent cases ---

    @Test
    void evaluate_panelAAbsent_returnsFail() {
        ReportContext context = contextWith(Map.of(
                2, panelWithRaw(2, 50.0)
        ));
        ThresholdConfig config = buildConfig(1, null, 2, null, "GT");

        assertEquals(ChecklistStatus.FAIL,
                strategy.evaluate(panelWithRaw(1, null), config, context));
    }

    @Test
    void evaluate_panelBAbsent_returnsFail() {
        ReportContext context = contextWith(Map.of(
                1, panelWithRaw(1, 100.0)
        ));
        ThresholdConfig config = buildConfig(1, null, 2, null, "GT");

        assertEquals(ChecklistStatus.FAIL,
                strategy.evaluate(panelWithRaw(1, 100.0), config, context));
    }

    // --- Direct rawValue comparison (no fieldPath) ---

    @Test
    void evaluate_GT_valueAGreaterThanValueB_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluateSimple(100.0, 50.0, "GT"));
    }

    @Test
    void evaluate_GT_valueAEqualToValueB_returnsFail() {
        assertEquals(ChecklistStatus.FAIL, evaluateSimple(50.0, 50.0, "GT"));
    }

    @Test
    void evaluate_LT_valueALessThanValueB_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluateSimple(30.0, 50.0, "LT"));
    }

    @Test
    void evaluate_EQ_valuesEqual_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluateSimple(42.0, 42.0, "EQ"));
    }

    @Test
    void evaluate_NEQ_valuesDiffer_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluateSimple(42.0, 43.0, "NEQ"));
    }

    @Test
    void evaluate_GTE_valueAGreaterOrEqual_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluateSimple(50.0, 50.0, "GTE"));
        assertEquals(ChecklistStatus.PASS, evaluateSimple(51.0, 50.0, "GTE"));
    }

    @Test
    void evaluate_LTE_valueALessOrEqual_returnsPass() {
        assertEquals(ChecklistStatus.PASS, evaluateSimple(50.0, 50.0, "LTE"));
        assertEquals(ChecklistStatus.PASS, evaluateSimple(49.0, 50.0, "LTE"));
    }

    // --- String rawValue parsing ---

    @Test
    void evaluate_stringRawValues_parsedAsDouble() {
        assertEquals(ChecklistStatus.PASS, evaluateSimple("100.5", "50.0", "GT"));
    }

    // --- MANUAL_REVIEW for non-numeric ---

    @Test
    void evaluate_nonNumericValueA_returnsManualReview() {
        assertEquals(ChecklistStatus.MANUAL_REVIEW, evaluateSimple("not-a-number", 50.0, "GT"));
    }

    @Test
    void evaluate_nonNumericValueB_returnsManualReview() {
        assertEquals(ChecklistStatus.MANUAL_REVIEW, evaluateSimple(50.0, "not-a-number", "GT"));
    }

    @Test
    void evaluate_nullRawValueA_returnsManualReview() {
        assertEquals(ChecklistStatus.MANUAL_REVIEW, evaluateSimple(null, 50.0, "GT"));
    }

    // --- fieldPath dot-notation navigation ---

    @Test
    void evaluate_fieldPath_navigatesNestedMap() {
        Map<String, Object> nestedA = new LinkedHashMap<>();
        nestedA.put("metrics", mapOf("cpu", 95.0));

        Map<String, Object> nestedB = new LinkedHashMap<>();
        nestedB.put("metrics", mapOf("cpu", 80.0));

        ReportContext context = contextWith(Map.of(
                1, panelWithRaw(1, nestedA),
                2, panelWithRaw(2, nestedB)
        ));
        ThresholdConfig config = buildConfig(1, "metrics.cpu", 2, "metrics.cpu", "GT");

        assertEquals(ChecklistStatus.PASS,
                strategy.evaluate(panelWithRaw(1, nestedA), config, context));
    }

    @Test
    void evaluate_fieldPath_invalidPath_returnsManualReview() {
        Map<String, Object> nested = mapOf("metrics", mapOf("cpu", 95.0));

        ReportContext context = contextWith(Map.of(
                1, panelWithRaw(1, nested),
                2, panelWithRaw(2, 50.0)
        ));
        ThresholdConfig config = buildConfig(1, "metrics.nonexistent", 2, null, "GT");

        assertEquals(ChecklistStatus.MANUAL_REVIEW,
                strategy.evaluate(panelWithRaw(1, nested), config, context));
    }

    @Test
    void evaluate_fieldPath_rawValueNotMap_returnsManualReview() {
        ReportContext context = contextWith(Map.of(
                1, panelWithRaw(1, 42.0),
                2, panelWithRaw(2, 50.0)
        ));
        ThresholdConfig config = buildConfig(1, "some.path", 2, null, "GT");

        assertEquals(ChecklistStatus.MANUAL_REVIEW,
                strategy.evaluate(panelWithRaw(1, 42.0), config, context));
    }

    // --- Unknown operator ---

    @Test
    void evaluate_unknownOperator_throwsIllegalArgumentException() {
        ReportContext context = contextWith(Map.of(
                1, panelWithRaw(1, 100.0),
                2, panelWithRaw(2, 50.0)
        ));
        ThresholdConfig config = buildConfig(1, null, 2, null, "INVALID");

        assertThrows(IllegalArgumentException.class,
                () -> strategy.evaluate(panelWithRaw(1, 100.0), config, context));
    }

    // --- Helper methods ---

    private ChecklistStatus evaluateSimple(Object rawA, Object rawB, String operator) {
        ReportContext context = contextWith(Map.of(
                1, panelWithRaw(1, rawA),
                2, panelWithRaw(2, rawB)
        ));
        ThresholdConfig config = buildConfig(1, null, 2, null, operator);
        return strategy.evaluate(panelWithRaw(1, rawA), config, context);
    }

    private PanelData panelWithRaw(int panelId, Object rawValue) {
        return new PanelData(panelId, "stat", rawValue, null, null);
    }

    private ReportContext contextWith(Map<Integer, PanelData> panels) {
        return new ReportContext(new HashMap<>(panels));
    }

    private ThresholdConfig buildConfig(int panelIdA, String fieldPathA,
                                        int panelIdB, String fieldPathB,
                                        String operator) {
        PanelValueRef refA = new PanelValueRef(panelIdA, fieldPathA);
        PanelValueRef refB = new PanelValueRef(panelIdB, fieldPathB);
        RelativeConfig relative = new RelativeConfig(refA, refB, operator);
        ThresholdConfig config = new ThresholdConfig();
        config.setType("RELATIVE");
        config.setRelative(relative);
        return config;
    }

    private Map<String, Object> mapOf(String key, Object value) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(key, value);
        return map;
    }
}
