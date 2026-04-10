package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.ThresholdConfig;

public interface ThresholdStrategy {

    ChecklistStatus evaluate(PanelData panelData, ThresholdConfig config, ReportContext context);

    String strategyType();
}
