package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.RowKey;
import com.liamdn.grafanareporter.model.TableValueRef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class TableValueResolverTest {

    private TableValueResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new TableValueResolver();
    }

    private ReportContext contextWith(PanelData... panels) {
        Map<Integer, PanelData> map = new HashMap<>();
        for (PanelData p : panels) {
            map.put(p.getPanelId(), p);
        }
        return new ReportContext(map);
    }

    private PanelData tablePanel(int panelId, List<Map<String, Object>> rows) {
        PanelData pd = new PanelData();
        pd.setPanelId(panelId);
        pd.setPanelType("table");
        pd.setTableRows(rows);
        return pd;
    }

    private List<Map<String, Object>> sampleRows() {
        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, Object> row0 = new LinkedHashMap<>();
        row0.put("host", "server-a");
        row0.put("cpu", 75.0);
        row0.put("memory", 60.0);
        rows.add(row0);

        Map<String, Object> row1 = new LinkedHashMap<>();
        row1.put("host", "server-b");
        row1.put("cpu", 90.0);
        row1.put("memory", 80.0);
        rows.add(row1);

        Map<String, Object> row2 = new LinkedHashMap<>();
        row2.put("host", "server-c");
        row2.put("cpu", 50.0);
        row2.put("memory", 40.0);
        rows.add(row2);
        return rows;
    }

    // --- FIXED_VALUE ---

    @Test
    void fixedValue_returnsValueDirectly() {
        TableValueRef ref = new TableValueRef();
        ref.setRefType("FIXED_VALUE");
        ref.setFixedValue(42.0);

        ResolvedValue result = resolver.resolve(ref, new ReportContext(Collections.emptyMap()));

        assertFalse(result.hasError());
        assertEquals(42.0, result.getValue());
    }

    // --- CELL by row index ---

    @Test
    void cellByRowIndex_returnsCorrectValue() {
        PanelData panel = tablePanel(1, sampleRows());
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("CELL");
        ref.setColumnName("cpu");
        ref.setRowIndex(1);

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertFalse(result.hasError());
        assertEquals(90.0, result.getValue());
    }

    @Test
    void cellByRowIndex_outOfBounds_returnsError() {
        PanelData panel = tablePanel(1, sampleRows());
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("CELL");
        ref.setColumnName("cpu");
        ref.setRowIndex(10);

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertTrue(result.hasError());
        assertTrue(result.getError().contains("out of bounds"));
    }

    @Test
    void cellByRowIndex_missingColumn_returnsError() {
        PanelData panel = tablePanel(1, sampleRows());
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("CELL");
        ref.setColumnName("nonexistent");
        ref.setRowIndex(0);

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertTrue(result.hasError());
        assertTrue(result.getError().contains("not found"));
    }

    // --- CELL by row key ---

    @Test
    void cellByRowKey_returnsCorrectValue() {
        PanelData panel = tablePanel(1, sampleRows());
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("CELL");
        ref.setColumnName("cpu");
        ref.setRowKey(new RowKey("host", "server-b"));

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertFalse(result.hasError());
        assertEquals(90.0, result.getValue());
    }

    @Test
    void cellByRowKey_noMatch_returnsError() {
        PanelData panel = tablePanel(1, sampleRows());
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("CELL");
        ref.setColumnName("cpu");
        ref.setRowKey(new RowKey("host", "server-z"));

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertTrue(result.hasError());
        assertTrue(result.getError().contains("No row found"));
    }

    // --- AGGREGATION: MAX, MIN, AVG ---

    @Test
    void aggregationMax_returnsMaxValue() {
        PanelData panel = tablePanel(1, sampleRows());
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("AGGREGATION");
        ref.setColumnName("cpu");
        ref.setAggregation("MAX");

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertFalse(result.hasError());
        assertEquals(90.0, result.getValue());
    }

    @Test
    void aggregationMin_returnsMinValue() {
        PanelData panel = tablePanel(1, sampleRows());
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("AGGREGATION");
        ref.setColumnName("cpu");
        ref.setAggregation("MIN");

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertFalse(result.hasError());
        assertEquals(50.0, result.getValue());
    }

    @Test
    void aggregationAvg_returnsAverageValue() {
        PanelData panel = tablePanel(1, sampleRows());
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("AGGREGATION");
        ref.setColumnName("cpu");
        ref.setAggregation("AVG");

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertFalse(result.hasError());
        // (75 + 90 + 50) / 3 = 71.666...
        assertEquals(71.666, (Double) result.getValue(), 0.01);
    }

    // --- AGGREGATION: ALL_CELLS_EQUAL ---

    @Test
    void allCellsEqual_allMatch_returnsPASS() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("status", "OK");
            rows.add(row);
        }
        PanelData panel = tablePanel(1, rows);
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("AGGREGATION");
        ref.setColumnName("status");
        ref.setAggregation("ALL_CELLS_EQUAL");
        ref.setFixedValue("OK");

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertFalse(result.hasError());
        assertEquals(ChecklistStatus.PASS, result.getValue());
    }

    @Test
    void allCellsEqual_notAllMatch_returnsFAIL() {
        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, Object> row0 = new LinkedHashMap<>();
        row0.put("status", "OK");
        rows.add(row0);
        Map<String, Object> row1 = new LinkedHashMap<>();
        row1.put("status", "ERROR");
        rows.add(row1);

        PanelData panel = tablePanel(1, rows);
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("AGGREGATION");
        ref.setColumnName("status");
        ref.setAggregation("ALL_CELLS_EQUAL");
        ref.setFixedValue("OK");

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertFalse(result.hasError());
        assertEquals(ChecklistStatus.FAIL, result.getValue());
    }

    // --- AGGREGATION: ANY_CELL_MATCHES ---

    @Test
    void anyCellMatches_oneMatches_returnsPASS() {
        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, Object> row0 = new LinkedHashMap<>();
        row0.put("status", "OK");
        rows.add(row0);
        Map<String, Object> row1 = new LinkedHashMap<>();
        row1.put("status", "ERROR");
        rows.add(row1);

        PanelData panel = tablePanel(1, rows);
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("AGGREGATION");
        ref.setColumnName("status");
        ref.setAggregation("ANY_CELL_MATCHES");
        ref.setFixedValue("OK");

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertFalse(result.hasError());
        assertEquals(ChecklistStatus.PASS, result.getValue());
    }

    @Test
    void anyCellMatches_noneMatch_returnsFAIL() {
        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, Object> row0 = new LinkedHashMap<>();
        row0.put("status", "ERROR");
        rows.add(row0);
        Map<String, Object> row1 = new LinkedHashMap<>();
        row1.put("status", "WARN");
        rows.add(row1);

        PanelData panel = tablePanel(1, rows);
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("AGGREGATION");
        ref.setColumnName("status");
        ref.setAggregation("ANY_CELL_MATCHES");
        ref.setFixedValue("OK");

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertFalse(result.hasError());
        assertEquals(ChecklistStatus.FAIL, result.getValue());
    }

    // --- Error cases ---

    @Test
    void missingPanelId_returnsError() {
        ReportContext ctx = new ReportContext(Collections.emptyMap());

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(99);
        ref.setRefType("CELL");
        ref.setColumnName("cpu");
        ref.setRowIndex(0);

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertTrue(result.hasError());
        assertTrue(result.getError().contains("Panel ID 99 not found"));
    }

    @Test
    void nullRef_returnsError() {
        ReportContext ctx = new ReportContext(Collections.emptyMap());

        ResolvedValue result = resolver.resolve(null, ctx);

        assertTrue(result.hasError());
        assertTrue(result.getError().contains("null"));
    }

    @Test
    void emptyTableRows_returnsError() {
        PanelData panel = tablePanel(1, Collections.emptyList());
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("CELL");
        ref.setColumnName("cpu");
        ref.setRowIndex(0);

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertTrue(result.hasError());
        assertTrue(result.getError().contains("no table rows"));
    }

    @Test
    void aggregationOnNonNumericColumn_returnsError() {
        PanelData panel = tablePanel(1, sampleRows());
        ReportContext ctx = contextWith(panel);

        TableValueRef ref = new TableValueRef();
        ref.setPanelId(1);
        ref.setRefType("AGGREGATION");
        ref.setColumnName("host");
        ref.setAggregation("MAX");

        ResolvedValue result = resolver.resolve(ref, ctx);

        assertTrue(result.hasError());
        assertTrue(result.getError().contains("No numeric values"));
    }
}
