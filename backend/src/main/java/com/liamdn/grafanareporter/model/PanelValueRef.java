package com.liamdn.grafanareporter.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PanelValueRef {
    private int panelId;
    private String fieldPath; // optional JSON path for structured panel data
}
