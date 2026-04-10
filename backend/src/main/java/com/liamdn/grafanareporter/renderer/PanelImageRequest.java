package com.liamdn.grafanareporter.renderer;

import com.liamdn.grafanareporter.model.TimeRange;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PanelImageRequest {
    private String connectionName;
    private String dashboardUid;
    private int panelId;
    private TimeRange timeRange;
}
