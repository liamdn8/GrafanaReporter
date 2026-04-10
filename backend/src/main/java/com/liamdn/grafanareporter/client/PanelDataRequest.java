package com.liamdn.grafanareporter.client;

import com.liamdn.grafanareporter.model.TimeRange;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PanelDataRequest {
    private String dashboardUid;
    private int panelId;
    private String datasourceType;
    private TimeRange timeRange;
}
