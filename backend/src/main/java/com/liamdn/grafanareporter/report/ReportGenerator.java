package com.liamdn.grafanareporter.report;

import com.liamdn.grafanareporter.model.ReportAssemblyRequest;

public interface ReportGenerator {
    String generateHtml(ReportAssemblyRequest request);
}
