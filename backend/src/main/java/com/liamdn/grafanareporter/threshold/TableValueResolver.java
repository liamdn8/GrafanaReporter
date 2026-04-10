package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.RowKey;
import com.liamdn.grafanareporter.model.TableValueRef;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class TableValueResolver {

    public ResolvedValue resolve(TableValueRef ref, ReportContext context) {
        if (ref == null) {
            return ResolvedValue.error("TableValueRef is null");
        }

        String refType = ref.getRefType();
        if ("FIXED_VALUE".equals(refType)) {
            return ResolvedValue.success(ref.getFixedValue());
        }

        PanelData panelData = context.getPanelData(ref.getPanelId());
        if (panelData == null) {
            return ResolvedValue.error("Panel ID " + ref.getPanelId() + " not found in report context");
        }

        List<Map<String, Object>> tableRows = panelData.getTableRows();
        if (tableRows == null || tableRows.isEmpty()) {
            return ResolvedValue.error("Panel ID " + ref.getPanelId() + " has no table rows");
        }

        if ("CELL".equals(refType)) {
            return resolveCell(ref, tableRows);
        } else if ("AGGREGATION".equals(refType)) {
            return resolveAggregation(ref, tableRows);
        } else {
            return ResolvedValue.error("Unknown refType: " + refType);
        }
    }

    private ResolvedValue resolveCell(TableValueRef ref, List<Map<String, Object>> tableRows) {
        String columnName = ref.getColumnName();
        if (columnName == null || columnName.isEmpty()) {
            return ResolvedValue.error("Column name is required for CELL resolution");
        }

        if (ref.getRowKey() != null) {
            return resolveCellByRowKey(ref.getRowKey(), columnName, tableRows);
        }

        if (ref.getRowIndex() != null) {
            return resolveCellByRowIndex(ref.getRowIndex(), columnName, tableRows);
        }

        return ResolvedValue.error("Either rowIndex or rowKey must be specified for CELL resolution");
    }

    private ResolvedValue resolveCellByRowIndex(int rowIndex, String columnName, List<Map<String, Object>> tableRows) {
        if (rowIndex < 0 || rowIndex >= tableRows.size()) {
            return ResolvedValue.error("Row index " + rowIndex + " is out of bounds (table has " + tableRows.size() + " rows)");
        }

        Map<String, Object> row = tableRows.get(rowIndex);
        if (!row.containsKey(columnName)) {
            return ResolvedValue.error("Column '" + columnName + "' not found in row " + rowIndex);
        }

        return ResolvedValue.success(row.get(columnName));
    }

    private ResolvedValue resolveCellByRowKey(RowKey rowKey, String columnName, List<Map<String, Object>> tableRows) {
        String keyColumn = rowKey.getKeyColumn();
        Object keyValue = rowKey.getKeyValue();

        if (keyColumn == null || keyColumn.isEmpty()) {
            return ResolvedValue.error("Row key column name is required");
        }

        for (Map<String, Object> row : tableRows) {
            Object cellValue = row.get(keyColumn);
            if (cellValue != null && cellValue.toString().equals(keyValue != null ? keyValue.toString() : null)) {
                if (!row.containsKey(columnName)) {
                    return ResolvedValue.error("Column '" + columnName + "' not found in matched row (key column '" + keyColumn + "' = '" + keyValue + "')");
                }
                return ResolvedValue.success(row.get(columnName));
            }
        }

        return ResolvedValue.error("No row found where column '" + keyColumn + "' equals '" + keyValue + "'");
    }

    private ResolvedValue resolveAggregation(TableValueRef ref, List<Map<String, Object>> tableRows) {
        String columnName = ref.getColumnName();
        if (columnName == null || columnName.isEmpty()) {
            return ResolvedValue.error("Column name is required for AGGREGATION resolution");
        }

        String aggregation = ref.getAggregation();
        if (aggregation == null || aggregation.isEmpty()) {
            return ResolvedValue.error("Aggregation function is required for AGGREGATION resolution");
        }

        // Verify column exists in at least one row
        boolean columnExists = tableRows.stream().anyMatch(row -> row.containsKey(columnName));
        if (!columnExists) {
            return ResolvedValue.error("Column '" + columnName + "' not found in table data");
        }

        switch (aggregation) {
            case "MAX":
                return resolveMax(columnName, tableRows);
            case "MIN":
                return resolveMin(columnName, tableRows);
            case "AVG":
                return resolveAvg(columnName, tableRows);
            case "ALL_CELLS_EQUAL":
                return resolveAllCellsEqual(ref, tableRows);
            case "ANY_CELL_MATCHES":
                return resolveAnyCellMatches(ref, tableRows);
            default:
                return ResolvedValue.error("Unknown aggregation function: " + aggregation);
        }
    }

    private ResolvedValue resolveMax(String columnName, List<Map<String, Object>> tableRows) {
        Double max = null;
        for (Map<String, Object> row : tableRows) {
            Double val = parseAsDouble(row.get(columnName));
            if (val != null) {
                max = (max == null) ? val : Math.max(max, val);
            }
        }
        if (max == null) {
            return ResolvedValue.error("No numeric values found in column '" + columnName + "'");
        }
        return ResolvedValue.success(max);
    }

    private ResolvedValue resolveMin(String columnName, List<Map<String, Object>> tableRows) {
        Double min = null;
        for (Map<String, Object> row : tableRows) {
            Double val = parseAsDouble(row.get(columnName));
            if (val != null) {
                min = (min == null) ? val : Math.min(min, val);
            }
        }
        if (min == null) {
            return ResolvedValue.error("No numeric values found in column '" + columnName + "'");
        }
        return ResolvedValue.success(min);
    }

    private ResolvedValue resolveAvg(String columnName, List<Map<String, Object>> tableRows) {
        double sum = 0;
        int count = 0;
        for (Map<String, Object> row : tableRows) {
            Double val = parseAsDouble(row.get(columnName));
            if (val != null) {
                sum += val;
                count++;
            }
        }
        if (count == 0) {
            return ResolvedValue.error("No numeric values found in column '" + columnName + "'");
        }
        return ResolvedValue.success(sum / count);
    }

    private ResolvedValue resolveAllCellsEqual(TableValueRef ref, List<Map<String, Object>> tableRows) {
        String columnName = ref.getColumnName();
        Object target = ref.getFixedValue();

        for (Map<String, Object> row : tableRows) {
            Object cellValue = row.get(columnName);
            if (!objectsEqual(cellValue, target)) {
                return ResolvedValue.success(ChecklistStatus.FAIL);
            }
        }
        return ResolvedValue.success(ChecklistStatus.PASS);
    }

    private ResolvedValue resolveAnyCellMatches(TableValueRef ref, List<Map<String, Object>> tableRows) {
        String columnName = ref.getColumnName();
        Object target = ref.getFixedValue();

        for (Map<String, Object> row : tableRows) {
            Object cellValue = row.get(columnName);
            if (objectsEqual(cellValue, target)) {
                return ResolvedValue.success(ChecklistStatus.PASS);
            }
        }
        return ResolvedValue.success(ChecklistStatus.FAIL);
    }

    private boolean objectsEqual(Object a, Object b) {
        if (a == null && b == null) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        // Compare by string representation to handle type mismatches (e.g., Integer vs Double)
        return a.toString().equals(b.toString());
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
}
