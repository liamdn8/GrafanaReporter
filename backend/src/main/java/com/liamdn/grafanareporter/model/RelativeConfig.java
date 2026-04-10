package com.liamdn.grafanareporter.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RelativeConfig {
    private PanelValueRef valueA;
    private PanelValueRef valueB;
    private String operator; // GT | LT | EQ | NEQ | GTE | LTE
}
