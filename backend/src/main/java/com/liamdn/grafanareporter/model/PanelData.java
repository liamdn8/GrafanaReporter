package com.liamdn.grafanareporter.model;

import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PanelData {
    private int panelId;
    private String panelType;
    private Object rawValue;
    private List<Map<String, Object>> tableRows;
    private String textContent;
}
