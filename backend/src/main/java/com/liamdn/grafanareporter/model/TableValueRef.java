package com.liamdn.grafanareporter.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TableValueRef {
    private int panelId;
    private String refType;       // CELL | AGGREGATION | FIXED_VALUE
    private String columnName;
    private Integer rowIndex;
    private RowKey rowKey;
    private String aggregation;   // MAX | MIN | AVG | ALL_CELLS_EQUAL | ANY_CELL_MATCHES
    private Object fixedValue;
}
