package com.liamdn.grafanareporter.report;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * View model for a single checklist item in the Thymeleaf report template.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChecklistItemView {
    private String panelTitle;
    private String panelType;
    private String status;
    private String evaluatedValue;
    private String thresholdDescription;
    private String resolutionError;
    private String imageBase64;
}
