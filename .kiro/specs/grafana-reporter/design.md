# Design Document: Grafana Reporter

## Overview

The Grafana Reporter is a JavaFX desktop application backed by Spring Boot that auto-generates checklist-style reports from Grafana dashboards. A single process starts both the Spring application context and the JavaFX window. The backend service layer connects to one or more Grafana instances (configured statically in `application.yaml`), fetches dashboard and panel metadata, captures panel images, evaluates each panel against configurable pass/fail thresholds, and assembles the results into HTML or PDF reports. The JavaFX desktop UI calls the service layer directly (in-process, no HTTP) to let users browse dashboards, configure thresholds per panel, select a time range, and view or export the generated reports. The REST API endpoints remain available for external integrations but are not used by the desktop UI.

Key design goals:
- **Single-process desktop app** — JavaFX UI and Spring Boot run in the same JVM; the UI calls service beans directly without HTTP overhead.
- **No Grafana Image Renderer plugin dependency** — panel images are captured directly via Grafana's built-in panel PNG endpoint.
- **Extensible threshold evaluation** — an adapter/strategy pattern allows new evaluation strategies to be added without touching existing logic.
- **Concurrent image capture** — panel images are fetched in parallel to keep report generation fast.
- **Static connection config** — all Grafana connections are defined in `application.yaml`; no runtime database configuration for connections.
- **REST API for external integrations** — all REST endpoints remain functional for programmatic access by external tools.

---

## Architecture

```mermaid
graph TD
    subgraph Desktop [JavaFX Desktop Application]
        UI_Dashboard[Dashboard Browser View]
        UI_Config[Report Configurator View]
        UI_Viewer[Report Viewer / History View]
    end

    subgraph Backend [Spring Boot Application Context]
        REST[REST Controllers\nexternal integrations only]
        ReportService[Report_Service]
        GrafanaClient[Grafana_Client]
        PanelRenderer[Panel_Renderer]
        ThresholdEngine[Threshold_Strategy Engine]
        ReportGenerator[Report_Generator]
        PDFRenderer[PDF_Renderer]
        HistoryStore[Report_History Store]
    end

    subgraph Config [application.yaml]
        GrafanaConnections[Grafana Connections\nname / url / token]
    end

    subgraph Grafana [Grafana Instance(s)]
        GrafanaAPI[Grafana HTTP API]
        GrafanaPNG[Panel PNG Endpoint]
    end

    UI_Dashboard -->|direct method call| GrafanaClient
    UI_Config -->|direct method call| ReportService
    UI_Viewer -->|direct method call| ReportService

    REST -.->|external clients| ReportService
    REST -.->|external clients| GrafanaClient

    ReportService --> GrafanaClient
    ReportService --> PanelRenderer
    ReportService --> ThresholdEngine
    ReportService --> ReportGenerator
    ReportGenerator --> PDFRenderer
    ReportGenerator --> HistoryStore

    GrafanaClient -->|HTTP + Bearer token| GrafanaAPI
    PanelRenderer -->|HTTP + Bearer token| GrafanaPNG

    Config --> GrafanaClient
```

### Request Flow — Report Generation (Desktop UI)

```mermaid
sequenceDiagram
    participant User
    participant DesktopUI as JavaFX Controller
    participant ReportService
    participant GrafanaClient
    participant PanelRenderer
    participant ThresholdEngine
    participant ReportGenerator

    User->>DesktopUI: Click "Generate Report" button
    DesktopUI->>ReportService: generateReport(request) [direct call on background thread]
    ReportService->>GrafanaClient: fetchPanelData(panels, timeRange) [per panel]
    ReportService->>PanelRenderer: captureImages(panels, timeRange) [concurrent]
    PanelRenderer-->>ReportService: panel images (PNG or placeholder)
    GrafanaClient-->>ReportService: panel data
    ReportService->>ThresholdEngine: evaluate(panelData, thresholdConfig) [per panel]
    ThresholdEngine-->>ReportService: ChecklistItem results
    ReportService->>ReportGenerator: assemble(checklistItems, images, metadata)
    ReportGenerator-->>ReportService: HTML Report
    ReportService-->>DesktopUI: ReportResult (HTML + report ID)
    DesktopUI-->>User: Display report in WebView
```

---

## Components and Interfaces

### Grafana_Client

Responsible for all HTTP communication with Grafana instances. Reads connection details from `application.yaml` at startup, validates each connection via the health endpoint, and attaches Bearer tokens to every request.

```java
public interface GrafanaClient {
    List<GrafanaConnectionStatus> getConnectionStatuses();
    List<DashboardSummary> searchDashboards(String connectionName);
    DashboardDetail getDashboard(String connectionName, String dashboardUid);
    PanelQueryResult queryPanelData(String connectionName, PanelDataRequest request);
}
```

- Uses Spring's `WebClient` (non-blocking) or `RestClient` (blocking) — blocking chosen for simplicity given the orchestration model.
- One `RestClient` instance per named connection, pre-configured with base URL and `Authorization: Bearer <token>` header.
- On startup, calls `GET /api/health` for each connection; logs a warning on failure but does not prevent startup.

### Panel_Renderer

Captures panel PNG images by calling Grafana's built-in render endpoint:

```
GET /render/d-solo/{dashboardUid}?panelId={panelId}&from={from}&to={to}&width=800&height=400&tz=UTC
```

This endpoint is part of Grafana's core (no plugin required) and returns a PNG image directly.

```java
public interface PanelRenderer {
    CompletableFuture<PanelImage> captureImage(PanelImageRequest request);
    List<PanelImage> captureImagesParallel(List<PanelImageRequest> requests);
}
```

- Uses a dedicated `ExecutorService` (virtual threads or fixed pool) for concurrent capture.
- Per-panel timeout: 30 seconds. On timeout or non-2xx response, returns a `PanelImage` with `available=false` and a placeholder PNG.
- Images are returned as `byte[]` and embedded as Base64 data URIs in the HTML report.

### Threshold_Strategy Engine

Implements the Strategy pattern. Each strategy implements a common interface:

```java
public interface ThresholdStrategy {
    ChecklistStatus evaluate(PanelData panelData, ThresholdConfig config, ReportContext context);
    String strategyType(); // "NUMERIC_FIXED" | "TABLE_FIELD" | "TEXT_FIELD" | "RELATIVE"
}
```

A `ThresholdStrategyAdapter` (registry/factory) selects the correct strategy at runtime based on `ThresholdConfig.type`.

Strategies:
- `NumericFixedThresholdStrategy` — compares a scalar panel value against a fixed number using a configurable operator.
- `TableFieldThresholdStrategy` — resolves source and target from table panel data (cell reference or column aggregation), then applies the operator.
- `TextFieldThresholdStrategy` — compares text panel content against a string using equals / contains / regex.
- `RelativeComparisonThresholdStrategy` — compares two panel values against each other.

### Report_Service

The central orchestrator. Coordinates all steps of report generation:

```java
public interface ReportService {
    ReportResult generateReport(ReportRequest request);
    ReportMetadata getReportMetadata(String reportId);
    Page<ReportMetadata> listReports(Pageable pageable);
    byte[] getReportHtml(String reportId);
}
```

- Validates the time range (start < end).
- Fans out panel data fetches and image captures concurrently.
- Applies the 120-second overall timeout.
- Handles per-dashboard unreachability: marks all panels from that dashboard as "unavailable" and continues.

### Report_Generator

Assembles `ChecklistItem` results and `PanelImage` objects into an HTML document using a Thymeleaf template.

```java
public interface ReportGenerator {
    String generateHtml(ReportAssemblyRequest request);
}
```

- Groups checklist items by dashboard.
- Embeds panel images as Base64 data URIs so the HTML is self-contained.
- Includes: report title, generation timestamp, time range, pass/fail/manual-review summary counts, and one checklist item per panel.

### PDF_Renderer

Converts the HTML report to PDF using [OpenHTMLtoPDF](https://github.com/danfickle/openhtmltopdf) (pure Java, no headless browser required).

```java
public interface PdfRenderer {
    byte[] renderPdf(String htmlContent);
}
```

- Preserves images (Base64 data URIs are supported natively).
- Returns `byte[]` for streaming as a download response.

### Report_History Store

Persists report metadata and HTML content. Uses an embedded H2 database (default) or an external JDBC-compatible database configured in `application.yaml`.

```java
public interface ReportHistoryStore {
    String saveReport(ReportRecord record);
    Optional<ReportRecord> findById(String reportId);
    Page<ReportMetadata> listMetadata(Pageable pageable);
    void deleteExpiredReports(Instant cutoff);
}
```

- Metadata (title, timestamp, time range, panel count, pass/fail summary) stored in a relational table.
- Full HTML content stored as a CLOB/TEXT column or as a file on disk (configurable).
- A scheduled task runs daily to delete records older than 90 days.

---

## Data Models

### Configuration (application.yaml)

```yaml
grafana:
  connections:
    - name: production
      url: https://grafana.example.com
      token: glsa_xxxxxxxxxxxx
    - name: staging
      url: https://staging-grafana.example.com
      token: glsa_yyyyyyyyyyyy
```

Bound to:

```java
@ConfigurationProperties("grafana")
public class GrafanaProperties {
    private List<GrafanaConnectionConfig> connections;

    public record GrafanaConnectionConfig(
        String name,
        String url,
        String token
    ) {}
}
```

### Domain Models

```java
// Dashboard summary returned from search
public record DashboardSummary(
    String uid,
    String title,
    String folderName,
    List<String> tags
) {}

// Full dashboard with panels
public record DashboardDetail(
    String uid,
    String title,
    List<Panel> panels
) {}

public record Panel(
    int id,
    String title,
    String type,        // "graph", "stat", "table", "text", etc.
    String description,
    boolean supported
) {}

// Panel data returned from Grafana query
public record PanelData(
    int panelId,
    String panelType,
    Object rawValue,            // scalar for stat/gauge, List<Map<String,Object>> for table
    List<Map<String, Object>> tableRows,
    String textContent
) {}

// Panel image capture result
public record PanelImage(
    int panelId,
    boolean available,
    byte[] pngBytes,    // null if unavailable
    String errorMessage
) {}

// Threshold configuration (polymorphic by type)
public record ThresholdConfig(
    String type,                    // NUMERIC_FIXED | TABLE_FIELD | TEXT_FIELD | RELATIVE
    NumericFixedConfig numericFixed,
    TableFieldConfig tableField,
    TextFieldConfig textField,
    RelativeConfig relative
) {}

public record NumericFixedConfig(
    double threshold,
    String operator     // GT | LT | EQ | NEQ | GTE | LTE
) {}

public record TableFieldConfig(
    TableValueRef source,
    TableValueRef target,
    String operator     // GT | LT | EQ | NEQ (null when source uses ALL_CELLS_EQUAL)
) {}

public record TableValueRef(
    int panelId,
    String refType,         // CELL | AGGREGATION | FIXED_VALUE
    String columnName,
    Integer rowIndex,
    RowKey rowKey,
    String aggregation,     // MAX | MIN | AVG | ALL_CELLS_EQUAL | ANY_CELL_MATCHES
    Object fixedValue
) {}

public record RowKey(
    String keyColumn,
    Object keyValue
) {}

public record TextFieldConfig(
    String value,
    String matchType    // EQUALS | CONTAINS | REGEX
) {}

public record RelativeConfig(
    PanelValueRef valueA,
    PanelValueRef valueB,
    String operator     // GT | LT | EQ | NEQ | GTE | LTE
) {}

public record PanelValueRef(
    int panelId,
    String fieldPath    // optional JSON path for structured panel data
) {}

// Checklist item in the assembled report
public record ChecklistItem(
    int panelId,
    String panelTitle,
    String panelType,
    String dashboardUid,
    String dashboardTitle,
    ChecklistStatus status,     // PASS | FAIL | NOT_EVALUATED | MANUAL_REVIEW | UNAVAILABLE
    String evaluatedValue,
    String thresholdDescription,
    String resolutionError,
    PanelImage image
) {}

// Report assembly request
public record ReportAssemblyRequest(
    String title,
    Instant generatedAt,
    TimeRange timeRange,
    List<ChecklistItem> checklistItems
) {}

public record TimeRange(
    Instant from,
    Instant to
) {}

// Persisted report record
public record ReportRecord(
    String id,
    String title,
    Instant generatedAt,
    TimeRange timeRange,
    int panelCount,
    int passCount,
    int failCount,
    int manualReviewCount,
    String htmlContent,
    Instant expiresAt
) {}

public record ReportMetadata(
    String id,
    String title,
    Instant generatedAt,
    TimeRange timeRange,
    int panelCount,
    int passCount,
    int failCount,
    int manualReviewCount
) {}
```

### REST API Request/Response Models

```java
// POST /api/reports/generate
public record ReportGenerationRequest(
    String title,
    String connectionName,
    List<PanelSelection> panels,    // up to 50 panels, up to 10 dashboards
    TimeRange timeRange
) {}

public record PanelSelection(
    String dashboardUid,
    int panelId,
    ThresholdConfig threshold       // nullable
) {}

// GET /api/connections
public record ConnectionStatusResponse(
    String name,
    String url,
    boolean healthy,
    String errorMessage
) {}
```

---

## API Design

All endpoints are prefixed with `/api`.

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/health` | Service health check |
| `GET` | `/api/connections` | List configured Grafana connections and health status |
| `GET` | `/api/connections/{name}/dashboards` | List dashboards for a connection |
| `GET` | `/api/connections/{name}/dashboards/{uid}` | Get dashboard detail with panels |
| `POST` | `/api/reports/generate` | Generate a new report (returns HTML) |
| `GET` | `/api/reports` | Paginated list of report metadata (`?page=0&size=20`) |
| `GET` | `/api/reports/{id}` | Get full HTML report by ID |
| `GET` | `/api/reports/{id}/pdf` | Download report as PDF |

### POST /api/reports/generate

Request body:
```json
{
  "title": "Production Health Check",
  "connectionName": "production",
  "panels": [
    {
      "dashboardUid": "abc123",
      "panelId": 4,
      "threshold": {
        "type": "NUMERIC_FIXED",
        "numericFixed": { "threshold": 90.0, "operator": "GTE" }
      }
    },
    {
      "dashboardUid": "abc123",
      "panelId": 7,
      "threshold": {
        "type": "TABLE_FIELD",
        "tableField": {
          "source": { "refType": "AGGREGATION", "panelId": 7, "columnName": "value", "aggregation": "MAX" },
          "target": { "refType": "FIXED_VALUE", "fixedValue": 100 },
          "operator": "LT"
        }
      }
    }
  ],
  "timeRange": { "from": "2024-01-01T00:00:00Z", "to": "2024-01-01T06:00:00Z" }
}
```

Response: `200 OK` with `Content-Type: text/html` body (the full self-contained HTML report).

Errors:
- `400` — validation failure (e.g., start >= end, >50 panels, >10 dashboards)
- `504` — report generation exceeded 120 seconds
- `502` — Grafana connection failure

### GET /api/reports/{id}/pdf

Response: `200 OK` with `Content-Type: application/pdf` and `Content-Disposition: attachment; filename="report-{id}.pdf"`.

---

## Threshold Strategy Pattern Design

```mermaid
classDiagram
    class ThresholdStrategy {
        <<interface>>
        +evaluate(PanelData, ThresholdConfig, ReportContext) ChecklistStatus
        +strategyType() String
    }

    class ThresholdStrategyAdapter {
        -Map~String, ThresholdStrategy~ registry
        +evaluate(PanelData, ThresholdConfig, ReportContext) ChecklistStatus
        +register(ThresholdStrategy strategy)
    }

    class NumericFixedThresholdStrategy {
        +evaluate(PanelData, ThresholdConfig, ReportContext) ChecklistStatus
        +strategyType() String
    }

    class TableFieldThresholdStrategy {
        -TableValueResolver resolver
        +evaluate(PanelData, ThresholdConfig, ReportContext) ChecklistStatus
        +strategyType() String
    }

    class TextFieldThresholdStrategy {
        +evaluate(PanelData, ThresholdConfig, ReportContext) ChecklistStatus
        +strategyType() String
    }

    class RelativeComparisonThresholdStrategy {
        +evaluate(PanelData, ThresholdConfig, ReportContext) ChecklistStatus
        +strategyType() String
    }

    class TableValueResolver {
        +resolve(TableValueRef, ReportContext) ResolvedValue
        -resolveCell(TableValueRef, PanelData) ResolvedValue
        -resolveAggregation(TableValueRef, PanelData) ResolvedValue
    }

    ThresholdStrategy <|.. NumericFixedThresholdStrategy
    ThresholdStrategy <|.. TableFieldThresholdStrategy
    ThresholdStrategy <|.. TextFieldThresholdStrategy
    ThresholdStrategy <|.. RelativeComparisonThresholdStrategy
    ThresholdStrategyAdapter o-- ThresholdStrategy
    TableFieldThresholdStrategy --> TableValueResolver
```

### TableFieldThresholdStrategy — Resolution Logic

The `TableValueResolver` handles the complexity of cross-panel references and aggregations:

1. **Cell reference with row index**: `tableRows.get(rowIndex).get(columnName)`
2. **Cell reference with row key**: find the first row where `row.get(keyColumn).equals(keyValue)`, then get `columnName`
3. **Aggregation — MAX/MIN/AVG**: stream the column values, parse as `Double`, apply the aggregation function
4. **Aggregation — ALL_CELLS_EQUAL**: check every cell in the column equals the target value; returns `PASS` or `FAIL` directly (no operator applied)
5. **Aggregation — ANY_CELL_MATCHES**: check if at least one cell satisfies `operator(cell, target)`; returns `PASS` or `FAIL` directly

Cross-panel references: `ReportContext` holds a `Map<Integer, PanelData>` keyed by panel ID, populated before evaluation begins. If a referenced panel ID is absent, the strategy returns `FAIL` with a descriptive `resolutionError`.

---

## Panel Rendering Approach

Grafana exposes a built-in panel rendering endpoint that does not require the Grafana Image Renderer plugin:

```
GET /render/d-solo/{dashboardUid}
    ?panelId={panelId}
    &from={epochMs}
    &to={epochMs}
    &width=800
    &height=400
    &tz=UTC
```

This endpoint is available in all Grafana versions ≥ 6.x and returns a PNG image rendered server-side by Grafana itself. The `Panel_Renderer` calls this endpoint with the same Bearer token used for API calls.

**Concurrency model:**

```java
// Virtual threads (Java 21+) for I/O-bound concurrent image capture
try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
    List<CompletableFuture<PanelImage>> futures = requests.stream()
        .map(req -> CompletableFuture
            .supplyAsync(() -> captureOne(req), executor)
            .orTimeout(30, TimeUnit.SECONDS)
            .exceptionally(ex -> PanelImage.placeholder(req.panelId(), ex.getMessage())))
        .toList();
    return futures.stream().map(CompletableFuture::join).toList();
}
```

Each capture runs independently; a single panel failure does not block others. The overall 120-second report timeout is enforced at the `ReportService` level using `CompletableFuture.allOf(...).get(120, TimeUnit.SECONDS)`.

---

## Report Storage Approach

Reports are stored using Spring Data JPA with an H2 embedded database by default. For production, any JDBC-compatible database (PostgreSQL, MySQL) can be configured via `application.yaml`.

**Schema:**

```sql
CREATE TABLE report_metadata (
    id          VARCHAR(36) PRIMARY KEY,
    title       VARCHAR(255) NOT NULL,
    generated_at TIMESTAMP NOT NULL,
    time_from   TIMESTAMP NOT NULL,
    time_to     TIMESTAMP NOT NULL,
    panel_count INT NOT NULL,
    pass_count  INT NOT NULL,
    fail_count  INT NOT NULL,
    manual_review_count INT NOT NULL,
    expires_at  TIMESTAMP NOT NULL
);

CREATE TABLE report_content (
    report_id   VARCHAR(36) PRIMARY KEY REFERENCES report_metadata(id),
    html_content TEXT NOT NULL
);
```

- `report_metadata` is queried for the history list (no large content loaded).
- `report_content` is fetched only when a specific report is requested.
- A `@Scheduled` task runs daily at midnight and deletes records where `expires_at < NOW()`.
- `expires_at` is set to `generated_at + 90 days` at insert time.

---

## JavaFX Application Bootstrap

The application runs as a single process that starts both the Spring application context and the JavaFX UI. The main class extends `javafx.application.Application` and initializes Spring Boot during the JavaFX `init()` lifecycle phase.

```java
public class GrafanaReporterApp extends Application {

    private ConfigurableApplicationContext springContext;

    @Override
    public void init() {
        // Start Spring Boot context on the init thread (not the FX thread)
        springContext = SpringApplication.run(GrafanaReporterBackendApplication.class);
    }

    @Override
    public void start(Stage primaryStage) throws Exception {
        // Load the main FXML layout
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/main.fxml"));
        loader.setControllerFactory(springContext::getBean); // Spring-managed controllers
        Parent root = loader.load();

        primaryStage.setTitle("Grafana Reporter");
        primaryStage.setScene(new Scene(root, 1200, 800));
        primaryStage.show();
    }

    @Override
    public void stop() {
        springContext.close();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
```

Key points:
- `init()` runs on a non-FX thread, so Spring Boot startup does not block the UI.
- `loader.setControllerFactory(springContext::getBean)` enables Spring dependency injection into all FXML controllers — controllers are declared as `@Component` beans and receive service beans via `@Autowired` or constructor injection.
- `stop()` closes the Spring context cleanly when the window is closed.
- The Spring Boot main class (`GrafanaReporterBackendApplication`) is a standard `@SpringBootApplication` that starts the web server for the REST API on a configurable port (default 8080). External clients can still call the REST endpoints while the desktop UI is running.

---

## JavaFX UI Component Structure

```
src/main/java/com/liamdn/grafanareporter/ui/
├── GrafanaReporterApp.java              # Main Application class (extends javafx.application.Application)
├── controller/
│   ├── MainController.java             # Root layout controller (TabPane navigation)
│   ├── ConnectionSelectorController.java  # ComboBox to pick active Grafana connection
│   ├── DashboardBrowserController.java    # ListView of dashboards with search TextField
│   ├── PanelListController.java           # TableView of panels within a dashboard
│   ├── ReportConfiguratorController.java  # Wizard: panel selection + threshold config + time range
│   ├── ThresholdEditorController.java     # ComboBox strategy selector + dynamic form pane
│   ├── TimeRangePickerController.java     # DatePicker + preset buttons
│   ├── ReportViewerController.java        # WebView to render HTML report + Download PDF button
│   └── ReportHistoryController.java       # TableView of past reports with pagination
│
src/main/resources/fxml/
├── main.fxml                            # Root layout: TabPane with Dashboard, Report, History tabs
├── connection-selector.fxml             # Connection ComboBox (included in main layout)
├── dashboard-browser.fxml               # Dashboard list view
├── panel-list.fxml                      # Panel table view
├── report-configurator.fxml             # Report configuration wizard
├── threshold-editor.fxml                # Threshold strategy form
├── time-range-picker.fxml               # Time range controls
├── report-viewer.fxml                   # WebView + PDF download button
└── report-history.fxml                  # Report history table
```

### JavaFX Controls by View

| View | JavaFX Controls | Purpose |
|------|----------------|---------|
| Connection Selector | `ComboBox<String>`, status `Circle` (green/red) | Pick active Grafana connection, show health |
| Dashboard Browser | `TextField` (search), `ListView<DashboardSummary>` | Browse and filter dashboards |
| Panel List | `TableView<Panel>` with columns: title, type, supported | Select panels for report; checkbox column for selection |
| Report Configurator | `ListView<PanelSelection>`, `Button` (add/remove/generate) | Manage selected panels, trigger report generation |
| Threshold Editor | `ComboBox<String>` (strategy type), dynamic sub-pane | Configure threshold per panel |
| Numeric Fixed Form | `TextField` (threshold value), `ComboBox<String>` (operator) | Configure numeric threshold |
| Table Field Form | `ComboBox` (ref type), `TextField` (column, row), `ComboBox` (aggregation, operator) | Configure table field comparison |
| Text Field Form | `TextField` (value), `ComboBox<String>` (match type) | Configure text comparison |
| Relative Comparison Form | `TextField` (panel ID A, field path A, panel ID B, field path B), `ComboBox` (operator) | Configure relative comparison |
| Time Range Picker | `DatePicker` (from/to), `TextField` (time HH:mm), preset `Button`s | Select time range |
| Report Viewer | `WebView`, `Button` (Download PDF) | Display HTML report, trigger PDF export via `FileChooser` |
| Report History | `TableView<ReportMetadata>` with columns: title, timestamp, pass, fail, manual review; `Button` (prev/next page) | Browse past reports |

### Service Injection into Controllers

All JavaFX controllers are Spring `@Component` beans. The `FXMLLoader` uses `springContext::getBean` as its controller factory, so controllers receive backend services via standard Spring injection:

```java
@Component
public class DashboardBrowserController {

    private final GrafanaClient grafanaClient;

    @Autowired
    public DashboardBrowserController(GrafanaClient grafanaClient) {
        this.grafanaClient = grafanaClient;
    }

    @FXML
    private ListView<DashboardSummary> dashboardListView;

    @FXML
    private TextField searchField;

    @FXML
    public void initialize() {
        // Load dashboards on background thread, update UI on FX thread
    }
}
```

### Background Threading Model

JavaFX requires all UI updates to happen on the FX Application Thread. All service layer calls (which may involve HTTP to Grafana) run on background threads:

```java
// Example: generating a report from the UI
Task<ReportResult> task = new Task<>() {
    @Override
    protected ReportResult call() {
        return reportService.generateReport(request);
    }
};
task.setOnSucceeded(e -> {
    ReportResult result = task.getValue();
    webView.getEngine().loadContent(result.htmlContent());
});
task.setOnFailed(e -> {
    Alert alert = new Alert(Alert.AlertType.ERROR, task.getException().getMessage());
    alert.showAndWait();
});
new Thread(task).start();
```

This pattern is used consistently across all controllers for any operation that calls the service layer.

### PDF Export Flow

The "Download PDF" button in the Report Viewer triggers the following flow:

1. User clicks "Download PDF" → `FileChooser` dialog opens for save location.
2. On background thread: call `pdfRenderer.renderPdf(htmlContent)` to get `byte[]`.
3. Write `byte[]` to the file chosen by the user.
4. On success: show confirmation `Alert`. On failure: show error `Alert`.

```java
FileChooser fileChooser = new FileChooser();
fileChooser.setTitle("Save Report as PDF");
fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF Files", "*.pdf"));
fileChooser.setInitialFileName("report-" + reportId + ".pdf");
File file = fileChooser.showSaveDialog(stage);
if (file != null) {
    Task<Void> pdfTask = new Task<>() {
        @Override
        protected Void call() throws Exception {
            byte[] pdfBytes = pdfRenderer.renderPdf(htmlContent);
            Files.write(file.toPath(), pdfBytes);
            return null;
        }
    };
    pdfTask.setOnSucceeded(e -> new Alert(Alert.AlertType.INFORMATION, "PDF saved.").showAndWait());
    pdfTask.setOnFailed(e -> new Alert(Alert.AlertType.ERROR, "PDF export failed.").showAndWait());
    new Thread(pdfTask).start();
}
```

### User Workflow

The desktop UI mirrors the same user workflows as the original design:

1. **Browse dashboards** — Select a Grafana connection from the `ComboBox`, browse dashboards in the `ListView`, click a dashboard to see its panels in the `TableView`.
2. **Select panels** — Check panels to add them to the report configuration. Selected panels appear in the Report Configurator tab.
3. **Configure thresholds** — For each selected panel, pick a threshold strategy from the `ComboBox` and fill in the strategy-specific form fields.
4. **Set time range** — Use preset buttons or custom `DatePicker` + time fields to define the report time window.
5. **Generate report** — Click "Generate Report". A progress indicator shows while the service layer works. On completion, the HTML report loads in the `WebView`.
6. **View/export** — View the report in the embedded `WebView`. Click "Download PDF" to save via `FileChooser`. Past reports are accessible from the History tab's `TableView`.



---

## Correctness Properties

*A property is a characteristic or behavior that should hold true across all valid executions of a system — essentially, a formal statement about what the system should do. Properties serve as the bridge between human-readable specifications and machine-verifiable correctness guarantees.*

### Property 1: Numeric operator symmetry

*For any* numeric value `v` and threshold `t`, evaluating `GT(v, t)` should produce the opposite result of `LTE(v, t)`, and evaluating `LT(v, t)` should produce the opposite result of `GTE(v, t)`.

**Validates: Requirements 5.2a, 5.3, 5.4**

### Property 2: Table aggregation consistency

*For any* non-empty list of numeric values representing a table column, `MAX(column) >= AVG(column) >= MIN(column)`.

**Validates: Requirements 5.2b**

### Property 3: Panel flattening completeness

*For any* Grafana dashboard JSON containing panels (including panels nested within row panels), the flattened panel list should contain every leaf panel with its id, title, type, and description preserved.

**Validates: Requirements 3.1, 3.2, 3.4**

### Property 4: Time range validation rejects invalid ranges

*For any* `TimeRange` where `from` is equal to or later than `to`, the validation should reject the request and no report should be generated.

**Validates: Requirements 6.2, 6.3**

### Property 5: HTML report completeness

*For any* `ReportAssemblyRequest` containing checklist items from one or more dashboards, the generated HTML should contain the report title, generation timestamp, time range, and one section per distinct dashboard, with each checklist item's panel title, status, and panel image present.

**Validates: Requirements 7.2, 7.3, 9.3**

### Property 6: Unreachable dashboard isolation

*For any* report generation request where a subset of dashboards are unreachable, only the checklist items belonging to unreachable dashboards should have `UNAVAILABLE` status; items from reachable dashboards should be evaluated normally.

**Validates: Requirements 9.5**

### Property 7: Report persistence round trip

*For any* `ReportRecord`, saving it to the history store and then retrieving it by ID should return a record with identical HTML content, title, and metadata.

**Validates: Requirements 10.3**

### Property 8: Report list ordering

*For any* set of persisted reports, `listMetadata` should return them ordered by `generatedAt` descending (most recent first).

**Validates: Requirements 10.2**

### Property 9: Report expiry minimum

*For any* saved report, the `expiresAt` timestamp should be at least 90 days after the `generatedAt` timestamp.

**Validates: Requirements 10.5**

### Property 10: Token secrecy

*For any* Grafana connection configuration and any API response or error message produced by the system, the authentication token value should never appear in the response body, error message, or structured error output.

**Validates: Requirements 1.6, 11.3**

### Property 11: Structured error responses

*For any* unhandled exception thrown during request processing, the API response should be HTTP 500 with a JSON body containing both an `errorCode` field and a `message` field.

**Validates: Requirements 12.1**

### Property 12: PDF valid output

*For any* valid HTML report string, `renderPdf` should produce a non-empty byte array whose first four bytes are the PDF magic bytes (`%PDF`).

**Validates: Requirements 8.1**

---

## Error Handling

### Backend Error Handling

| Error Scenario | Handling | HTTP Status (REST API) | Desktop UI |
|---|---|---|---|
| Grafana health check fails at startup | Log warning, continue startup | N/A | N/A |
| Grafana API returns 401/403 | Throw `GrafanaAuthException`, log connection name + endpoint | 502 | `Alert.ERROR` with message |
| Grafana API returns other non-2xx | Throw `GrafanaDashboardException` | 502 | `Alert.ERROR` with message |
| Panel image capture timeout (30s) | Return placeholder `PanelImage` with `available=false` | N/A (handled internally) | Panel shown with placeholder |
| Report generation timeout (120s) | Throw `ReportTimeoutException` | 504 | `Alert.ERROR` informing user of timeout |
| Time range validation failure (start >= end) | Throw `ValidationException` | 400 | Inline validation error on DatePicker |
| Panel count > 50 or dashboard count > 10 | Throw `ValidationException` | 400 | Generate button disabled / `Alert.WARNING` |
| Report not found by ID | Throw `ReportNotFoundException` | 404 | `Alert.WARNING` with message |
| PDF conversion failure | Throw `RuntimeException` | 500 | `Alert.ERROR` informing PDF export unavailable |
| Unhandled exception | Caught by `@RestControllerAdvice`, return structured JSON | 500 | `Alert.ERROR` with generic message |

### Desktop UI Error Handling Pattern

All service calls from JavaFX controllers use the `Task` pattern with `setOnFailed` handlers that display `Alert` dialogs:

```java
task.setOnFailed(e -> {
    Throwable ex = task.getException();
    String message = (ex instanceof GrafanaAuthException)
        ? "Grafana authentication failed. Check your API token."
        : ex.getMessage();
    Platform.runLater(() -> new Alert(Alert.AlertType.ERROR, message).showAndWait());
});
```

Grafana tokens are never included in error messages shown to the user or logged to console.

---

## Testing Strategy

### Unit Tests

Unit tests cover specific examples, edge cases, and error conditions:

- **Threshold strategies**: Each strategy tested with concrete pass/fail examples, null config (NOT_EVALUATED), unsupported panel type (MANUAL_REVIEW), missing panel data (FAIL with resolution error).
- **Table value resolver**: Cell-by-index, cell-by-key, aggregation functions, missing column/row errors.
- **Report generator**: HTML output contains expected sections, Base64 images, placeholder handling.
- **PDF renderer**: Non-empty output, %PDF magic bytes.
- **Report history store**: Save/find round trip, list ordering, expiry deletion.
- **REST controllers**: `@SpringBootTest` + `MockMvc` for request/response validation, error codes, Content-Type headers.
- **Validation**: Time range rejection, panel count limits, dashboard count limits.

### Property-Based Tests

Property-based tests verify universal properties across many generated inputs. Each test runs a minimum of 100 iterations.

Library: [jqwik](https://jqwik.net/) (JUnit 5 compatible property-based testing for Java).

| Property | Test Tag | Min Iterations |
|---|---|---|
| Property 1: Operator symmetry | `Feature: grafana-reporter, Property 1: Numeric operator symmetry` | 100 |
| Property 2: Aggregation consistency | `Feature: grafana-reporter, Property 2: Table aggregation consistency` | 100 |
| Property 3: Panel flattening completeness | `Feature: grafana-reporter, Property 3: Panel flattening completeness` | 100 |
| Property 4: Time range validation | `Feature: grafana-reporter, Property 4: Time range validation rejects invalid ranges` | 100 |
| Property 5: HTML report completeness | `Feature: grafana-reporter, Property 5: HTML report completeness` | 100 |
| Property 6: Unreachable dashboard isolation | `Feature: grafana-reporter, Property 6: Unreachable dashboard isolation` | 100 |
| Property 7: Report persistence round trip | `Feature: grafana-reporter, Property 7: Report persistence round trip` | 100 |
| Property 8: Report list ordering | `Feature: grafana-reporter, Property 8: Report list ordering` | 100 |
| Property 9: Report expiry minimum | `Feature: grafana-reporter, Property 9: Report expiry minimum` | 100 |
| Property 10: Token secrecy | `Feature: grafana-reporter, Property 10: Token secrecy` | 100 |
| Property 11: Structured error responses | `Feature: grafana-reporter, Property 11: Structured error responses` | 100 |
| Property 12: PDF valid output | `Feature: grafana-reporter, Property 12: PDF valid output` | 100 |

### JavaFX UI Testing

JavaFX UI components are not suitable for property-based testing. UI testing uses:

- **TestFX** for automated JavaFX UI interaction tests (click buttons, verify controls populated).
- **Manual testing** for visual layout, responsiveness, and user workflow validation.
- Key scenarios: connection selection populates dashboard list, panel selection updates configurator, threshold form renders correct fields per strategy type, report displays in WebView, PDF export via FileChooser works end-to-end.

### Integration Tests

Integration tests verify end-to-end behavior with mocked Grafana endpoints:

- Full report generation flow: mock Grafana API + render endpoint → verify HTML report produced.
- REST API contract: `MockMvc` tests for all endpoints with valid and invalid inputs.
- Error propagation: Grafana auth failure → 502, timeout → 504, validation → 400.
