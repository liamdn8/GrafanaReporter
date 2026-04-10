package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.PanelValueRef;
import com.liamdn.grafanareporter.model.RelativeConfig;
import com.liamdn.grafanareporter.model.ThresholdConfig;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class RelativeComparisonThresholdStrategy implements ThresholdStrategy {

    @Override
    public String strategyType() {
        return "RELATIVE";
    }

    @Override
    public ChecklistStatus evaluate(PanelData panelData, ThresholdConfig config, ReportContext context) {
        RelativeConfig relative = config.getRelative();
        PanelValueRef refA = relative.getValueA();
        PanelValueRef refB = relative.getValueB();

        PanelData panelA = context.getPanelData(refA.getPanelId());
        if (panelA == null) {
            return ChecklistStatus.FAIL;
        }

        PanelData panelB = context.getPanelData(refB.getPanelId());
        if (panelB == null) {
            return ChecklistStatus.FAIL;
        }

        Object rawA = resolveValue(panelA, refA.getFieldPath());
        Object rawB = resolveValue(panelB, refB.getFieldPath());

        Double valueA = parseAsDouble(rawA);
        Double valueB = parseAsDouble(rawB);

        if (valueA == null || valueB == null) {
            return ChecklistStatus.MANUAL_REVIEW;
        }

        boolean conditionMet = applyOperator(valueA, valueB, relative.getOperator());
        return conditionMet ? ChecklistStatus.PASS : ChecklistStatus.FAIL;
    }

    @SuppressWarnings("unchecked")
    private Object resolveValue(PanelData panel, String fieldPath) {
        Object raw = panel.getRawValue();
        if (fieldPath == null || fieldPath.isEmpty()) {
            return raw;
        }
        // Navigate dot-notation path through nested Maps
        String[] segments = fieldPath.split("\\.");
        Object current = raw;
        for (String segment : segments) {
            if (current instanceof Map) {
                current = ((Map<String, Object>) current).get(segment);
            } else {
                return null;
            }
        }
        return current;
    }

    private Double parseAsDouble(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (value instanceof String) {
            try {
                return Double.parseDouble((String) value);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private boolean applyOperator(double a, double b, String operator) {
        switch (operator) {
            case "GT":
                return a > b;
            case "LT":
                return a < b;
            case "EQ":
                return Double.compare(a, b) == 0;
            case "NEQ":
                return Double.compare(a, b) != 0;
            case "GTE":
                return a >= b;
            case "LTE":
                return a <= b;
            default:
                throw new IllegalArgumentException("Unknown operator: " + operator);
        }
    }
}
