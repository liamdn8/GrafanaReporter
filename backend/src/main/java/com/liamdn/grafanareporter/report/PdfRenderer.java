package com.liamdn.grafanareporter.report;

/**
 * Converts an HTML report to PDF bytes.
 */
public interface PdfRenderer {

    /**
     * Renders the given HTML content as a PDF document.
     *
     * @param htmlContent the full HTML string to convert
     * @return the PDF document as a byte array
     */
    byte[] renderPdf(String htmlContent);
}
