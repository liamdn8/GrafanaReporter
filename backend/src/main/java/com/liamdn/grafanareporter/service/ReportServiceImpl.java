package com.liamdn.grafanareporter.service;

import com.liamdn.grafanareporter.client.GrafanaClient;
import com.liamdn.grafanareporter.client.PanelDataRequest;
import com.liamdn.grafanareporter.dto.PanelSelection;
import com.liamdn.grafanareporter.dto.ReportGenerationRequest;
import com.liamdn.grafanareporter.exception.ReportNotFoundException;
import com.liamdn.grafanareporter.exception.ReportTimeoutException;
import com.liamdn.grafanareporter.model.ChecklistItem;
import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.DashboardDetail;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.PanelImage;
import com.liamdn.grafanareporter.model.ReportAssemblyRequest;
import com.liamdn.grafanareporter.model.ReportMetadata;
import com.liamdn.grafanareporter.model.ReportRecord;
import com.liamdn.grafanareporter.model.TimeRange;
import com.liamdn.grafanareporter.persistence.ReportHistoryStore;
import com.liamdn.grafanareporter.renderer.PanelImageRequest;
import com.liamdn.grafanareporter.renderer.PanelRenderer;
import com.liamdn.grafanareporter.report.ReportGenerator;
import com.liamdn.grafanareporter.threshold.ReportContext;
import com.liamdn.grafanareporter.threshold.ThresholdStrategyAdapter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import javax.validation.ValidationException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

@Service
public class ReportServiceImpl implements ReportService {

    private static final Logger log = LoggerFactory.getLogger(ReportServiceImpl.class);

    private static final int MAX_PANELS = 50;
    private static final int MAX_DASHBOARDS = 10;
    private static final long REPORT_TIMEOUT_SECONDS = 120;

    private final GrafanaClient grafanaClient;
    private final PanelRenderer panelRenderer;
    private final ThresholdStrategyAdapter thresholdStrategyAdapter;
    private final ReportGenerator reportGenerator;
    private final ReportHistoryStore reportHistoryStore;
    private final ExecutorService executorService;

    public ReportServiceImpl(GrafanaClient grafanaClient,
                             PanelRenderer panelRenderer,
                             ThresholdStrategyAdapter thresholdStrategyAdapter,
                             ReportGenerator reportGenerator,
                             ReportHistoryStore reportHistoryStore) {
        this.grafanaClient = grafanaClient;
        this.panelRenderer = panelRenderer;
        this.thresholdStrategyAdapter = thresholdStrategyAdapter;
        this.reportGenerator = reportGenerator;
        this.reportHistoryStore = reportHistoryStore;
        this.executorService = Executors.newFixedThreadPool(10);
    }

    @Override
    public ReportResult generateReport(ReportGenerationRequest request) {
        // 1. Validate time range
        TimeRange timeRange = request.getTimeRange();
        if (timeRange == null || timeRange.getFrom() == null || timeRange.getTo() == null) {
            throw new ValidationException("Time range with from and to is required");
        }
        if (!timeRange.getFrom().isBefore(timeRange.getTo())) {
            throw new ValidationException("Time range start must be before end");
        }

        // 2. Validate panel and dashboard counts
        List<PanelSelection> panels = request.getPanels();
        if (panels == null || panels.isEmpty()) {
            throw new ValidationException("At least one panel must be selected");
        }
        if (panels.size() > MAX_PANELS) {
            throw new ValidationException("Panel count exceeds maximum of " + MAX_PANELS);
        }
        Set<String> distinctDashboards = panels.stream()
                .map(PanelSelection::getDashboardUid)
                .collect(Collectors.toSet());
        if (distinctDashboards.size() > MAX_DASHBOARDS) {
            throw new ValidationException("Dashboard count exceeds maximum of " + MAX_DASHBOARDS);
        }

        try {
            // 3. Fetch panel data concurrently and 4. Capture images in parallel
            CompletableFuture<Map<Integer, PanelData>> panelDataFuture =
                    fetchPanelDataConcurrently(request.getConnectionName(), panels, timeRange);

            List<PanelImageRequest> imageRequests = panels.stream()
                    .map(ps -> new PanelImageRequest(
                            request.getConnectionName(),
                            ps.getDashboardUid(),
                            ps.getPanelId(),
                            timeRange))
                    .collect(Collectors.toList());

            CompletableFuture<List<PanelImage>> imagesFuture =
                    CompletableFuture.supplyAsync(
                            () -> panelRenderer.captureImagesParallel(imageRequests),
                            executorService);

            // 5. Wrap in allOf with 120s timeout
            CompletableFuture.allOf(panelDataFuture, imagesFuture)
                    .get(REPORT_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            Map<Integer, PanelData> panelDataMap = panelDataFuture.join();
            List<PanelImage> panelImages = imagesFuture.join();

            // Build image lookup
            Map<Integer, PanelImage> imageMap = new HashMap<>();
            for (PanelImage img : panelImages) {
                imageMap.put(img.getPanelId(), img);
            }

            // Build dashboard title lookup
            Map<String, String> dashboardTitles = fetchDashboardTitles(
                    request.getConnectionName(), distinctDashboards);

            // Build ReportContext
            ReportContext context = new ReportContext(panelDataMap);

            // 6. Evaluate thresholds for each panel
            List<ChecklistItem> checklistItems = new ArrayList<>();
            int passCount = 0;
            int failCount = 0;
            int manualReviewCount = 0;

            for (PanelSelection ps : panels) {
                PanelData panelData = panelDataMap.get(ps.getPanelId());
                PanelImage image = imageMap.getOrDefault(ps.getPanelId(),
                        PanelImage.placeholder(ps.getPanelId(), "Image not captured"));

                ChecklistItem item = new ChecklistItem();
                item.setPanelId(ps.getPanelId());
                item.setDashboardUid(ps.getDashboardUid());
                item.setDashboardTitle(dashboardTitles.getOrDefault(ps.getDashboardUid(), ps.getDashboardUid()));
                item.setImage(image);

                if (panelData == null) {
                    // Dashboard was unreachable — mark UNAVAILABLE
                    item.setStatus(ChecklistStatus.UNAVAILABLE);
                    item.setResolutionError("Panel data unavailable — dashboard may be unreachable");
                    item.setPanelTitle("Panel " + ps.getPanelId());
                    item.setPanelType("unknown");
                } else {
                    item.setPanelTitle("Panel " + panelData.getPanelId());
                    item.setPanelType(panelData.getPanelType() != null ? panelData.getPanelType() : "unknown");

                    try {
                        ChecklistStatus status = thresholdStrategyAdapter.evaluate(
                                panelData, ps.getThreshold(), context);
                        item.setStatus(status);

                        if (panelData.getRawValue() != null) {
                            item.setEvaluatedValue(String.valueOf(panelData.getRawValue()));
                        }
                        if (ps.getThreshold() != null) {
                            item.setThresholdDescription(ps.getThreshold().getType());
                        }
                    } catch (Exception e) {
                        log.warn("Threshold evaluation failed for panel {}: {}",
                                ps.getPanelId(), e.getMessage());
                        item.setStatus(ChecklistStatus.MANUAL_REVIEW);
                        item.setResolutionError("Evaluation error: " + e.getMessage());
                    }
                }

                switch (item.getStatus()) {
                    case PASS:
                        passCount++;
                        break;
                    case FAIL:
                        failCount++;
                        break;
                    case MANUAL_REVIEW:
                        manualReviewCount++;
                        break;
                    default:
                        break;
                }

                checklistItems.add(item);
            }

            // 7. Generate HTML
            Instant generatedAt = Instant.now();
            ReportAssemblyRequest assemblyRequest = new ReportAssemblyRequest(
                    request.getTitle(),
                    generatedAt,
                    timeRange,
                    checklistItems
            );
            String htmlContent = reportGenerator.generateHtml(assemblyRequest);

            // 8. Save report
            ReportRecord record = new ReportRecord();
            record.setTitle(request.getTitle());
            record.setGeneratedAt(generatedAt);
            record.setTimeRange(timeRange);
            record.setPanelCount(panels.size());
            record.setPassCount(passCount);
            record.setFailCount(failCount);
            record.setManualReviewCount(manualReviewCount);
            record.setHtmlContent(htmlContent);

            String reportId = reportHistoryStore.saveReport(record);

            // 9. Return result
            return new ReportResult(reportId, htmlContent);

        } catch (TimeoutException e) {
            throw new ReportTimeoutException(
                    "Report generation exceeded " + REPORT_TIMEOUT_SECONDS + " seconds", e);
        } catch (ReportTimeoutException e) {
            throw e;
        } catch (Exception e) {
            if (e.getCause() instanceof ReportTimeoutException) {
                throw (ReportTimeoutException) e.getCause();
            }
            log.error("Report generation failed", e);
            throw new RuntimeException("Report generation failed: " + e.getMessage(), e);
        }
    }

    @Override
    public ReportMetadata getReportMetadata(String reportId) {
        return reportHistoryStore.findById(reportId)
                .map(record -> new ReportMetadata(
                        record.getId(),
                        record.getTitle(),
                        record.getGeneratedAt(),
                        record.getTimeRange(),
                        record.getPanelCount(),
                        record.getPassCount(),
                        record.getFailCount(),
                        record.getManualReviewCount()))
                .orElseThrow(() -> new ReportNotFoundException(reportId));
    }

    @Override
    public Page<ReportMetadata> listReports(Pageable pageable) {
        return reportHistoryStore.listMetadata(pageable);
    }

    @Override
    public String getReportHtml(String reportId) {
        return reportHistoryStore.findById(reportId)
                .map(ReportRecord::getHtmlContent)
                .orElseThrow(() -> new ReportNotFoundException(reportId));
    }

    // --- Private helpers ---

    private CompletableFuture<Map<Integer, PanelData>> fetchPanelDataConcurrently(
            String connectionName, List<PanelSelection> panels, TimeRange timeRange) {

        return CompletableFuture.supplyAsync(() -> {
            Map<Integer, PanelData> result = new HashMap<>();
            List<CompletableFuture<Void>> futures = new ArrayList<>();

            // Track which dashboards are unreachable
            Set<String> unreachableDashboards = java.util.Collections.synchronizedSet(
                    new java.util.HashSet<>());

            for (PanelSelection ps : panels) {
                CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                    if (unreachableDashboards.contains(ps.getDashboardUid())) {
                        return; // Skip panels from already-known unreachable dashboards
                    }
                    try {
                        PanelDataRequest dataRequest = new PanelDataRequest(
                                ps.getDashboardUid(),
                                ps.getPanelId(),
                                null,
                                timeRange
                        );
                        PanelData data = grafanaClient.queryPanelData(connectionName, dataRequest);
                        synchronized (result) {
                            result.put(ps.getPanelId(), data);
                        }
                    } catch (Exception e) {
                        log.warn("Failed to fetch panel data for panel {} on dashboard '{}': {}",
                                ps.getPanelId(), ps.getDashboardUid(), e.getMessage());
                        unreachableDashboards.add(ps.getDashboardUid());
                    }
                }, executorService);
                futures.add(future);
            }

            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
            return result;
        }, executorService);
    }

    private Map<String, String> fetchDashboardTitles(String connectionName, Set<String> dashboardUids) {
        Map<String, String> titles = new HashMap<>();
        for (String uid : dashboardUids) {
            try {
                DashboardDetail detail = grafanaClient.getDashboard(connectionName, uid);
                titles.put(uid, detail.getTitle());
            } catch (Exception e) {
                log.warn("Failed to fetch dashboard title for '{}': {}", uid, e.getMessage());
                titles.put(uid, uid);
            }
        }
        return titles;
    }
}
