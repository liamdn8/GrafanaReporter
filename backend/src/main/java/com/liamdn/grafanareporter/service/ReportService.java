package com.liamdn.grafanareporter.service;

import com.liamdn.grafanareporter.dto.ReportGenerationRequest;
import com.liamdn.grafanareporter.model.ReportMetadata;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ReportService {

    ReportResult generateReport(ReportGenerationRequest request);

    ReportMetadata getReportMetadata(String reportId);

    Page<ReportMetadata> listReports(Pageable pageable);

    String getReportHtml(String reportId);
}
