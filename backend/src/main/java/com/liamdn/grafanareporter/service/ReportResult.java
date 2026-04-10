package com.liamdn.grafanareporter.service;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReportResult {
    private String reportId;
    private String htmlContent;
}
