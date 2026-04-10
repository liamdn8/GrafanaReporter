package com.liamdn.grafanareporter.report;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;

@Component
public class PdfRendererImpl implements PdfRenderer {

    private static final Logger log = LoggerFactory.getLogger(PdfRendererImpl.class);

    @Override
    public byte[] renderPdf(String htmlContent) {
        try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.withHtmlContent(htmlContent, "/");
            builder.toStream(outputStream);
            builder.run();
            return outputStream.toByteArray();
        } catch (Exception e) {
            log.error("Failed to render PDF from HTML content", e);
            throw new RuntimeException("PDF rendering failed: " + e.getMessage(), e);
        }
    }
}
