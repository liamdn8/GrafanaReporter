package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.exception.UnsupportedStrategyException;
import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.ThresholdConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class ThresholdStrategyAdapterTest {

    private ThresholdStrategyAdapter adapter;

    @BeforeEach
    void setUp() {
        ThresholdStrategy fakeStrategy = new ThresholdStrategy() {
            @Override
            public ChecklistStatus evaluate(PanelData panelData, ThresholdConfig config, ReportContext context) {
                return ChecklistStatus.PASS;
            }

            @Override
            public String strategyType() {
                return "NUMERIC_FIXED";
            }
        };

        adapter = new ThresholdStrategyAdapter(Arrays.asList(fakeStrategy));
    }

    @Test
    void evaluate_nullConfig_returnsNotEvaluated() {
        PanelData panelData = new PanelData(1, "stat", 42.0, null, null);
        ReportContext context = new ReportContext(new HashMap<>());

        ChecklistStatus result = adapter.evaluate(panelData, null, context);

        assertEquals(ChecklistStatus.NOT_EVALUATED, result);
    }

    @Test
    void evaluate_knownStrategy_delegatesToStrategy() {
        PanelData panelData = new PanelData(1, "stat", 42.0, null, null);
        ThresholdConfig config = new ThresholdConfig();
        config.setType("NUMERIC_FIXED");
        ReportContext context = new ReportContext(new HashMap<>());

        ChecklistStatus result = adapter.evaluate(panelData, config, context);

        assertEquals(ChecklistStatus.PASS, result);
    }

    @Test
    void evaluate_unknownStrategy_throwsUnsupportedStrategyException() {
        PanelData panelData = new PanelData(1, "stat", 42.0, null, null);
        ThresholdConfig config = new ThresholdConfig();
        config.setType("UNKNOWN_TYPE");
        ReportContext context = new ReportContext(new HashMap<>());

        UnsupportedStrategyException ex = assertThrows(
                UnsupportedStrategyException.class,
                () -> adapter.evaluate(panelData, config, context)
        );

        assertEquals("UNKNOWN_TYPE", ex.getStrategyType());
    }

    @Test
    void constructor_multipleStrategies_registersAll() {
        ThresholdStrategy strategyA = new ThresholdStrategy() {
            @Override
            public ChecklistStatus evaluate(PanelData panelData, ThresholdConfig config, ReportContext context) {
                return ChecklistStatus.PASS;
            }

            @Override
            public String strategyType() {
                return "TYPE_A";
            }
        };

        ThresholdStrategy strategyB = new ThresholdStrategy() {
            @Override
            public ChecklistStatus evaluate(PanelData panelData, ThresholdConfig config, ReportContext context) {
                return ChecklistStatus.FAIL;
            }

            @Override
            public String strategyType() {
                return "TYPE_B";
            }
        };

        ThresholdStrategyAdapter multiAdapter = new ThresholdStrategyAdapter(Arrays.asList(strategyA, strategyB));

        ThresholdConfig configA = new ThresholdConfig();
        configA.setType("TYPE_A");
        ThresholdConfig configB = new ThresholdConfig();
        configB.setType("TYPE_B");

        PanelData panelData = new PanelData(1, "stat", 42.0, null, null);
        ReportContext context = new ReportContext(new HashMap<>());

        assertEquals(ChecklistStatus.PASS, multiAdapter.evaluate(panelData, configA, context));
        assertEquals(ChecklistStatus.FAIL, multiAdapter.evaluate(panelData, configB, context));
    }

    @Test
    void constructor_emptyList_allTypesThrowUnsupported() {
        ThresholdStrategyAdapter emptyAdapter = new ThresholdStrategyAdapter(Collections.emptyList());

        ThresholdConfig config = new ThresholdConfig();
        config.setType("NUMERIC_FIXED");
        PanelData panelData = new PanelData(1, "stat", 42.0, null, null);
        ReportContext context = new ReportContext(new HashMap<>());

        assertThrows(UnsupportedStrategyException.class,
                () -> emptyAdapter.evaluate(panelData, config, context));
    }
}
