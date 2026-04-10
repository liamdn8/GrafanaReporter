package com.liamdn.grafanareporter.model;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReportRecord {
    private String id;
    private String title;
    private Instant generatedAt;
    private TimeRange timeRange;
    private int panelCount;
    private int passCount;
    private int failCount;
    private int manualReviewCount;
    private String htmlContent;
    private Instant expiresAt;
}
