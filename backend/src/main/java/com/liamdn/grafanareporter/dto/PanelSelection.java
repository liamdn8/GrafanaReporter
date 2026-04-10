package com.liamdn.grafanareporter.dto;

import com.liamdn.grafanareporter.model.ThresholdConfig;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PanelSelection {
    private String dashboardUid;
    private int panelId;
    private ThresholdConfig threshold; // nullable
}
