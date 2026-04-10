package com.liamdn.grafanareporter.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ThresholdConfig {
    private String type; // NUMERIC_FIXED | TABLE_FIELD | TEXT_FIELD | RELATIVE
    private NumericFixedConfig numericFixed;
    private TableFieldConfig tableField;
    private TextFieldConfig textField;
    private RelativeConfig relative;
}
