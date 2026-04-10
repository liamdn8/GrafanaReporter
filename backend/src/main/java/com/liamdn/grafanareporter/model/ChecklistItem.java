package com.liamdn.grafanareporter.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChecklistItem {
    private int panelId;
    private String panelTitle;
    private String panelType;
    private String dashboardUid;
    private String dashboardTitle;
    private ChecklistStatus status;
    private String evaluatedValue;
    private String thresholdDescription;
    private String resolutionError;
    private PanelImage image;
}
