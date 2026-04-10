package com.liamdn.grafanareporter.renderer;

import com.liamdn.grafanareporter.model.PanelImage;

import java.util.List;

public interface PanelRenderer {

    /**
     * Capture a single panel image from Grafana's render endpoint.
     */
    PanelImage captureImage(PanelImageRequest request);

    /**
     * Capture multiple panel images concurrently.
     * On failure (timeout, HTTP error), returns PanelImage.placeholder() for that panel.
     */
    List<PanelImage> captureImagesParallel(List<PanelImageRequest> requests);
}
