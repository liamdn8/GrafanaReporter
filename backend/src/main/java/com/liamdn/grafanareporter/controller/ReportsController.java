package com.liamdn.grafanareporter.controller;

import com.liamdn.grafanareporter.dto.ReportGenerationRequest;
import com.liamdn.grafanareporter.model.ReportMetadata;
import com.liamdn.grafanareporter.report.PdfRenderer;
import com.liamdn.grafanareporter.service.ReportResult;
import com.liamdn.grafanareporter.service.ReportService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/reports")
public class ReportsController {

    private final ReportService reportService;
    private final PdfRenderer pdfRenderer;

    public ReportsController(ReportService reportService, PdfRenderer pdfRenderer) {
        this.reportService = reportService;
        this.pdfRenderer = pdfRenderer;
    }

    @PostMapping("/generate")
    public ResponseEntity<String> generateReport(@Valid @RequestBody ReportGenerationRequest request) {
        ReportResult result = reportService.generateReport(request);
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(result.getHtmlContent());
    }

    @GetMapping
    public Page<ReportMetadata> listReports(Pageable pageable) {
        return reportService.listReports(pageable);
    }

    @GetMapping("/{id}")
    public ResponseEntity<String> getReport(@PathVariable String id) {
        String html = reportService.getReportHtml(id);
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(html);
    }

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> getReportPdf(@PathVariable String id) {
        String html = reportService.getReportHtml(id);
        byte[] pdfBytes = pdfRenderer.renderPdf(html);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"report-" + id + ".pdf\"")
                .body(pdfBytes);
    }
}
