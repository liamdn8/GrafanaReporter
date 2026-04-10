package com.liamdn.grafanareporter.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TextFieldConfig {
    private String value;
    private String matchType; // EQUALS | CONTAINS | REGEX
}
