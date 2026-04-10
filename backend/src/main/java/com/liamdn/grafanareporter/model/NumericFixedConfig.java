package com.liamdn.grafanareporter.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class NumericFixedConfig {
    private double threshold;
    private String operator; // GT | LT | EQ | NEQ | GTE | LTE
}
