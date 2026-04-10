package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.model.PanelData;

import java.util.Collections;
import java.util.Map;

public class ReportContext {

    private final Map<Integer, PanelData> panelDataByPanelId;

    public ReportContext(Map<Integer, PanelData> panelDataByPanelId) {
        this.panelDataByPanelId = panelDataByPanelId != null
                ? Collections.unmodifiableMap(panelDataByPanelId)
                : Collections.emptyMap();
    }

    public Map<Integer, PanelData> getPanelDataByPanelId() {
        return panelDataByPanelId;
    }

    public PanelData getPanelData(int panelId) {
        return panelDataByPanelId.get(panelId);
    }
}
