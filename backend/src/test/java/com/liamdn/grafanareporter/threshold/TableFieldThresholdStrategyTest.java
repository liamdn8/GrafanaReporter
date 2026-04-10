package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class TableFieldThresholdStrategyTest {

    private TableFieldThresholdStrategy strategy;
    private TableValueResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new TableValueResolver();
        strategy = new TableFieldThresholdStrategy(resolver);
    }

    @Test
    void strategyType_returnsTableField() {
        assertEquals("TABLE_FIELD", strategy.strategyType());
    }

    // --- Numeric comparison with CELL references ---

    @Test
    void evaluate_GT_sourceGreaterThanTarget_returnsPass() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("metric", "cpu", "value", 95.0)
        ));

        ThresholdConfig config = buildConfig(
                cellRef(1, "value", 0),
                fixedValueRef(90.0),
                "GT"
        );

        assertEquals(ChecklistStatus.PASS, strategy.evaluate(dummyPanelData(), config, context));
    }

    @Test
    void evaluate_GT_sourceLessThanTarget_returnsFail() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("metric", "cpu", "value", 85.0)
        ));

        ThresholdConfig config = buildConfig(
                cellRef(1, "value", 0),
                fixedValueRef(90.0),
                "GT"
        );

        assertEquals(ChecklistStatus.FAIL, strategy.evaluate(dummyPanelData(), config, context));
    }

    @Test
    void evaluate_LT_sourceLessThanTarget_returnsPass() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("value", 50.0)
        ));

        ThresholdConfig config = buildConfig(
                cellRef(1, "value", 0),
                fixedValueRef(100.0),
                "LT"
        );

        assertEquals(ChecklistStatus.PASS, strategy.evaluate(dummyPanelData(), config, context));
    }

    @Test
    void evaluate_EQ_sourceEqualsTarget_returnsPass() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("value", 42.0)
        ));

        ThresholdConfig config = buildConfig(
                cellRef(1, "value", 0),
                fixedValueRef(42.0),
                "EQ"
        );

        assertEquals(ChecklistStatus.PASS, strategy.evaluate(dummyPanelData(), config, context));
    }

    @Test
    void evaluate_NEQ_sourceDiffersFromTarget_returnsPass() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("value", 42.0)
        ));

        ThresholdConfig config = buildConfig(
                cellRef(1, "value", 0),
                fixedValueRef(99.0),
                "NEQ"
        );

        assertEquals(ChecklistStatus.PASS, strategy.evaluate(dummyPanelData(), config, context));
    }

    // --- Cross-panel reference ---

    @Test
    void evaluate_crossPanelReference_returnsPass() {
        Map<Integer, PanelData> panels = new HashMap<>();
        panels.put(1, new PanelData(1, "table", null,
                List.of(Map.of("value", 100.0)), null));
        panels.put(2, new PanelData(2, "table", null,
                List.of(Map.of("value", 50.0)), null));
        ReportContext context = new ReportContext(panels);

        ThresholdConfig config = buildConfig(
                cellRef(1, "value", 0),
                cellRef(2, "value", 0),
                "GT"
        );

        assertEquals(ChecklistStatus.PASS, strategy.evaluate(dummyPanelData(), config, context));
    }

    // --- Resolution errors ---

    @Test
    void evaluate_missingPanelId_returnsFail() {
        ReportContext context = new ReportContext(new HashMap<>());

        ThresholdConfig config = buildConfig(
                cellRef(999, "value", 0),
                fixedValueRef(50.0),
                "GT"
        );

        assertEquals(ChecklistStatus.FAIL, strategy.evaluate(dummyPanelData(), config, context));
    }

    @Test
    void evaluate_targetResolutionError_returnsFail() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("value", 100.0)
        ));

        ThresholdConfig config = buildConfig(
                cellRef(1, "value", 0),
                cellRef(999, "value", 0),  // panel 999 doesn't exist
                "GT"
        );

        assertEquals(ChecklistStatus.FAIL, strategy.evaluate(dummyPanelData(), config, context));
    }

    @Test
    void evaluate_nullTableFieldConfig_returnsFail() {
        ReportContext context = new ReportContext(new HashMap<>());
        ThresholdConfig config = new ThresholdConfig();
        config.setType("TABLE_FIELD");
        // tableField is null

        assertEquals(ChecklistStatus.FAIL, strategy.evaluate(dummyPanelData(), config, context));
    }

    // --- ALL_CELLS_EQUAL aggregation ---

    @Test
    void evaluate_allCellsEqual_allMatch_returnsPass() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("status", "OK"),
                Map.of("status", "OK"),
                Map.of("status", "OK")
        ));

        TableValueRef source = new TableValueRef();
        source.setPanelId(1);
        source.setRefType("AGGREGATION");
        source.setColumnName("status");
        source.setAggregation("ALL_CELLS_EQUAL");
        source.setFixedValue("OK");

        ThresholdConfig config = buildConfig(source, fixedValueRef("OK"), null);

        assertEquals(ChecklistStatus.PASS, strategy.evaluate(dummyPanelData(), config, context));
    }

    @Test
    void evaluate_allCellsEqual_notAllMatch_returnsFail() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("status", "OK"),
                Map.of("status", "ERROR"),
                Map.of("status", "OK")
        ));

        TableValueRef source = new TableValueRef();
        source.setPanelId(1);
        source.setRefType("AGGREGATION");
        source.setColumnName("status");
        source.setAggregation("ALL_CELLS_EQUAL");
        source.setFixedValue("OK");

        ThresholdConfig config = buildConfig(source, fixedValueRef("OK"), null);

        assertEquals(ChecklistStatus.FAIL, strategy.evaluate(dummyPanelData(), config, context));
    }

    // --- ANY_CELL_MATCHES aggregation ---

    @Test
    void evaluate_anyCellMatches_oneMatches_returnsPass() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("status", "ERROR"),
                Map.of("status", "OK"),
                Map.of("status", "ERROR")
        ));

        TableValueRef source = new TableValueRef();
        source.setPanelId(1);
        source.setRefType("AGGREGATION");
        source.setColumnName("status");
        source.setAggregation("ANY_CELL_MATCHES");
        source.setFixedValue("OK");

        ThresholdConfig config = buildConfig(source, fixedValueRef("OK"), null);

        assertEquals(ChecklistStatus.PASS, strategy.evaluate(dummyPanelData(), config, context));
    }

    @Test
    void evaluate_anyCellMatches_noneMatch_returnsFail() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("status", "ERROR"),
                Map.of("status", "ERROR")
        ));

        TableValueRef source = new TableValueRef();
        source.setPanelId(1);
        source.setRefType("AGGREGATION");
        source.setColumnName("status");
        source.setAggregation("ANY_CELL_MATCHES");
        source.setFixedValue("OK");

        ThresholdConfig config = buildConfig(source, fixedValueRef("OK"), null);

        assertEquals(ChecklistStatus.FAIL, strategy.evaluate(dummyPanelData(), config, context));
    }

    // --- Non-numeric values ---

    @Test
    void evaluate_nonNumericValues_returnsManualReview() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("value", "not-a-number")
        ));

        ThresholdConfig config = buildConfig(
                cellRef(1, "value", 0),
                fixedValueRef("also-not-a-number"),
                "GT"
        );

        assertEquals(ChecklistStatus.MANUAL_REVIEW, strategy.evaluate(dummyPanelData(), config, context));
    }

    @Test
    void evaluate_nullOperator_returnsManualReview() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("value", 42.0)
        ));

        ThresholdConfig config = buildConfig(
                cellRef(1, "value", 0),
                fixedValueRef(50.0),
                null
        );

        assertEquals(ChecklistStatus.MANUAL_REVIEW, strategy.evaluate(dummyPanelData(), config, context));
    }

    // --- Aggregation with operator ---

    @Test
    void evaluate_maxAggregation_GT_returnsPass() {
        ReportContext context = contextWithTable(1, List.of(
                Map.of("value", 10.0),
                Map.of("value", 50.0),
                Map.of("value", 30.0)
        ));

        TableValueRef source = new TableValueRef();
        source.setPanelId(1);
        source.setRefType("AGGREGATION");
        source.setColumnName("value");
        source.setAggregation("MAX");

        ThresholdConfig config = buildConfig(source, fixedValueRef(40.0), "GT");

        // MAX is 50.0, which is > 40.0
        assertEquals(ChecklistStatus.PASS, strategy.evaluate(dummyPanelData(), config, context));
    }

    // --- Helper methods ---

    private PanelData dummyPanelData() {
        return new PanelData(1, "table", null, null, null);
    }

    private ReportContext contextWithTable(int panelId, List<Map<String, Object>> rows) {
        Map<Integer, PanelData> panels = new HashMap<>();
        panels.put(panelId, new PanelData(panelId, "table", null, rows, null));
        return new ReportContext(panels);
    }

    private TableValueRef cellRef(int panelId, String columnName, int rowIndex) {
        TableValueRef ref = new TableValueRef();
        ref.setPanelId(panelId);
        ref.setRefType("CELL");
        ref.setColumnName(columnName);
        ref.setRowIndex(rowIndex);
        return ref;
    }

    private TableValueRef fixedValueRef(Object value) {
        TableValueRef ref = new TableValueRef();
        ref.setRefType("FIXED_VALUE");
        ref.setFixedValue(value);
        return ref;
    }

    private ThresholdConfig buildConfig(TableValueRef source, TableValueRef target, String operator) {
        TableFieldConfig tableField = new TableFieldConfig();
        tableField.setSource(source);
        tableField.setTarget(target);
        tableField.setOperator(operator);

        ThresholdConfig config = new ThresholdConfig();
        config.setType("TABLE_FIELD");
        config.setTableField(tableField);
        return config;
    }
}
