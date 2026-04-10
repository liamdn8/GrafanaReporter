package com.liamdn.grafanareporter.report;

import com.liamdn.grafanareporter.model.ChecklistItem;
import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.ReportAssemblyRequest;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring5.SpringTemplateEngine;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class ReportGeneratorImpl implements ReportGenerator {

    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    private static final DateTimeFormatter RANGE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC);

    private final SpringTemplateEngine templateEngine;

    public ReportGeneratorImpl(SpringTemplateEngine templateEngine) {
        this.templateEngine = templateEngine;
    }

    @Override
    public String generateHtml(ReportAssemblyRequest request) {
        List<ChecklistItem> items = request.getChecklistItems();

        // Count statuses
        int passCount = 0;
        int failCount = 0;
        int manualReviewCount = 0;
        int notEvaluatedCount = 0;
        int unavailableCount = 0;

        for (ChecklistItem item : items) {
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
                case NOT_EVALUATED:
                    notEvaluatedCount++;
                    break;
                case UNAVAILABLE:
                    unavailableCount++;
                    break;
            }
        }

        // Group by dashboard title, preserving insertion order
        LinkedHashMap<String, List<ChecklistItemView>> dashboardGroups = new LinkedHashMap<>();
        for (ChecklistItem item : items) {
            String dashboardTitle = item.getDashboardTitle() != null
                    ? item.getDashboardTitle()
                    : item.getDashboardUid();
            dashboardGroups
                    .computeIfAbsent(dashboardTitle, k -> new ArrayList<>())
                    .add(toView(item));
        }

        // Build Thymeleaf context
        Context context = new Context();
        context.setVariable("title", request.getTitle());
        context.setVariable("generatedAt", TIMESTAMP_FORMATTER.format(request.getGeneratedAt()));
        context.setVariable("timeFrom", RANGE_FORMATTER.format(request.getTimeRange().getFrom()));
        context.setVariable("timeTo", RANGE_FORMATTER.format(request.getTimeRange().getTo()));
        context.setVariable("passCount", passCount);
        context.setVariable("failCount", failCount);
        context.setVariable("manualReviewCount", manualReviewCount);
        context.setVariable("notEvaluatedCount", notEvaluatedCount);
        context.setVariable("unavailableCount", unavailableCount);
        context.setVariable("dashboardGroups", dashboardGroups);

        return templateEngine.process("report", context);
    }

    private ChecklistItemView toView(ChecklistItem item) {
        String imageBase64 = null;
        if (item.getImage() != null && item.getImage().getPngBytes() != null) {
            imageBase64 = Base64.getEncoder().encodeToString(item.getImage().getPngBytes());
        }

        return new ChecklistItemView(
                item.getPanelTitle(),
                item.getPanelType(),
                item.getStatus() != null ? item.getStatus().name() : "NOT_EVALUATED",
                item.getEvaluatedValue(),
                item.getThresholdDescription(),
                item.getResolutionError(),
                imageBase64
        );
    }
}
