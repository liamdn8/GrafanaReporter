package com.liamdn.grafanareporter.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TableFieldConfig {
    private TableValueRef source;
    private TableValueRef target;
    private String operator; // GT | LT | EQ | NEQ (null when source uses ALL_CELLS_EQUAL)
}
