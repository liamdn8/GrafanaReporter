package com.liamdn.grafanareporter.renderer;

import com.liamdn.grafanareporter.model.PanelImage;
import com.liamdn.grafanareporter.model.TimeRange;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import javax.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class PanelRendererImpl implements PanelRenderer {

    private static final Logger log = LoggerFactory.getLogger(PanelRendererImpl.class);

    private static final int IMAGE_WIDTH = 800;
    private static final int IMAGE_HEIGHT = 400;
    private static final long PER_PANEL_TIMEOUT_SECONDS = 30;
    private static final int THREAD_POOL_SIZE = 10;

    private final Map<String, RestTemplate> grafanaRestClients;
    private final ExecutorService executorService;

    public PanelRendererImpl(Map<String, RestTemplate> grafanaRestClients) {
        this.grafanaRestClients = grafanaRestClients;
        this.executorService = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
    }

    @PreDestroy
    public void shutdown() {
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public PanelImage captureImage(PanelImageRequest request) {
        RestTemplate restTemplate = grafanaRestClients.get(request.getConnectionName());
        if (restTemplate == null) {
            log.error("No RestTemplate configured for connection '{}'", request.getConnectionName());
            return PanelImage.placeholder(request.getPanelId(),
                    "Unknown connection: " + request.getConnectionName());
        }

        String url = buildRenderUrl(request);

        try {
            ResponseEntity<byte[]> response = restTemplate.getForEntity(url, byte[].class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                PanelImage image = new PanelImage();
                image.setPanelId(request.getPanelId());
                image.setAvailable(true);
                image.setPngBytes(response.getBody());
                image.setErrorMessage(null);
                return image;
            } else {
                String msg = "Render endpoint returned HTTP " + response.getStatusCodeValue();
                log.warn("Panel image capture failed for panel {} on dashboard '{}': {}",
                        request.getPanelId(), request.getDashboardUid(), msg);
                return PanelImage.placeholder(request.getPanelId(), msg);
            }
        } catch (RestClientException e) {
            String msg = "Image capture failed: " + e.getMessage();
            log.warn("Panel image capture failed for panel {} on dashboard '{}': {}",
                    request.getPanelId(), request.getDashboardUid(), msg);
            return PanelImage.placeholder(request.getPanelId(), msg);
        }
    }

    @Override
    public List<PanelImage> captureImagesParallel(List<PanelImageRequest> requests) {
        List<CompletableFuture<PanelImage>> futures = new ArrayList<>();

        for (PanelImageRequest request : requests) {
            CompletableFuture<PanelImage> future = CompletableFuture.supplyAsync(
                    () -> captureImage(request), executorService);
            futures.add(future);
        }

        List<PanelImage> results = new ArrayList<>();
        for (int i = 0; i < futures.size(); i++) {
            PanelImageRequest request = requests.get(i);
            try {
                PanelImage image = futures.get(i).get(PER_PANEL_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                results.add(image);
            } catch (TimeoutException e) {
                log.warn("Panel image capture timed out after {}s for panel {} on dashboard '{}'",
                        PER_PANEL_TIMEOUT_SECONDS, request.getPanelId(), request.getDashboardUid());
                futures.get(i).cancel(true);
                results.add(PanelImage.placeholder(request.getPanelId(),
                        "Image capture timed out after " + PER_PANEL_TIMEOUT_SECONDS + " seconds"));
            } catch (Exception e) {
                log.warn("Panel image capture failed for panel {} on dashboard '{}': {}",
                        request.getPanelId(), request.getDashboardUid(), e.getMessage());
                results.add(PanelImage.placeholder(request.getPanelId(),
                        "Image capture failed: " + e.getMessage()));
            }
        }

        return results;
    }

    private String buildRenderUrl(PanelImageRequest request) {
        TimeRange timeRange = request.getTimeRange();
        long fromMs = timeRange.getFrom().toEpochMilli();
        long toMs = timeRange.getTo().toEpochMilli();

        return String.format("/render/d-solo/%s?panelId=%d&from=%d&to=%d&width=%d&height=%d&tz=UTC",
                request.getDashboardUid(),
                request.getPanelId(),
                fromMs,
                toMs,
                IMAGE_WIDTH,
                IMAGE_HEIGHT);
    }
}
