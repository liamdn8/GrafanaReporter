package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.TableFieldConfig;
import com.liamdn.grafanareporter.model.ThresholdConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class TableFieldThresholdStrategy implements ThresholdStrategy {

    private static final Logger log = LoggerFactory.getLogger(TableFieldThresholdStrategy.class);

    private final TableValueResolver resolver;

    public TableFieldThresholdStrategy(TableValueResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public String strategyType() {
        return "TABLE_FIELD";
    }

    @Override
    public ChecklistStatus evaluate(PanelData panelData, ThresholdConfig config, ReportContext context) {
        TableFieldConfig tableField = config.getTableField();
        if (tableField == null) {
            log.error("TableFieldConfig is null for TABLE_FIELD strategy");
            return ChecklistStatus.FAIL;
        }

        ResolvedValue sourceResolved = resolver.resolve(tableField.getSource(), context);
        if (sourceResolved.hasError()) {
            log.error("Source resolution error: {}", sourceResolved.getError());
            return ChecklistStatus.FAIL;
        }

        // If source resolved to a ChecklistStatus (from ALL_CELLS_EQUAL or ANY_CELL_MATCHES), return it directly
        if (sourceResolved.getValue() instanceof ChecklistStatus) {
            return (ChecklistStatus) sourceResolved.getValue();
        }

        ResolvedValue targetResolved = resolver.resolve(tableField.getTarget(), context);
        if (targetResolved.hasError()) {
            log.error("Target resolution error: {}", targetResolved.getError());
            return ChecklistStatus.FAIL;
        }

        // If target resolved to a ChecklistStatus, return it directly
        if (targetResolved.getValue() instanceof ChecklistStatus) {
            return (ChecklistStatus) targetResolved.getValue();
        }

        Double sourceValue = parseAsDouble(sourceResolved.getValue());
        Double targetValue = parseAsDouble(targetResolved.getValue());

        if (sourceValue == null || targetValue == null) {
            log.warn("Cannot parse resolved values as numeric — source: {}, target: {}",
                    sourceResolved.getValue(), targetResolved.getValue());
            return ChecklistStatus.MANUAL_REVIEW;
        }

        String operator = tableField.getOperator();
        if (operator == null) {
            log.warn("No operator specified for TABLE_FIELD strategy");
            return ChecklistStatus.MANUAL_REVIEW;
        }

        boolean conditionMet = applyOperator(sourceValue, targetValue, operator);
        return conditionMet ? ChecklistStatus.PASS : ChecklistStatus.FAIL;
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

    private boolean applyOperator(double source, double target, String operator) {
        switch (operator) {
            case "GT":
                return source > target;
            case "LT":
                return source < target;
            case "EQ":
                return Double.compare(source, target) == 0;
            case "NEQ":
                return Double.compare(source, target) != 0;
            default:
                throw new IllegalArgumentException("Unknown operator: " + operator);
        }
    }
}
