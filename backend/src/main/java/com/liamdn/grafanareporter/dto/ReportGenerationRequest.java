package com.liamdn.grafanareporter.dto;

import com.liamdn.grafanareporter.model.TimeRange;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReportGenerationRequest {
    private String title;
    private String connectionName;
    private List<PanelSelection> panels;
    private TimeRange timeRange;
}
