package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.NumericFixedConfig;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.ThresholdConfig;
import org.springframework.stereotype.Component;

@Component
public class NumericFixedThresholdStrategy implements ThresholdStrategy {

    @Override
    public String strategyType() {
        return "NUMERIC_FIXED";
    }

    @Override
    public ChecklistStatus evaluate(PanelData panelData, ThresholdConfig config, ReportContext context) {
        NumericFixedConfig numericFixed = config.getNumericFixed();
        Object rawValue = panelData.getRawValue();

        Double value = parseAsDouble(rawValue);
        if (value == null) {
            return ChecklistStatus.MANUAL_REVIEW;
        }

        double threshold = numericFixed.getThreshold();
        String operator = numericFixed.getOperator();

        boolean conditionMet = applyOperator(value, threshold, operator);
        return conditionMet ? ChecklistStatus.PASS : ChecklistStatus.FAIL;
    }

    private Double parseAsDouble(Object rawValue) {
        if (rawValue == null) {
            return null;
        }
        if (rawValue instanceof Number) {
            return ((Number) rawValue).doubleValue();
        }
        if (rawValue instanceof String) {
            try {
                return Double.parseDouble((String) rawValue);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private boolean applyOperator(double value, double threshold, String operator) {
        switch (operator) {
            case "GT":
                return value > threshold;
            case "LT":
                return value < threshold;
            case "EQ":
                return Double.compare(value, threshold) == 0;
            case "NEQ":
                return Double.compare(value, threshold) != 0;
            case "GTE":
                return value >= threshold;
            case "LTE":
                return value <= threshold;
            default:
                throw new IllegalArgumentException("Unknown operator: " + operator);
        }
    }
}
