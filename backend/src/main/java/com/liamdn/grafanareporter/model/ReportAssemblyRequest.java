package com.liamdn.grafanareporter.model;

import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReportAssemblyRequest {
    private String title;
    private Instant generatedAt;
    private TimeRange timeRange;
    private List<ChecklistItem> checklistItems;
}
