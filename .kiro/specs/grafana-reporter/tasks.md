# Implementation Plan: Grafana Reporter

## Overview

Implement the Grafana Reporter desktop application: a Java/Spring Boot backend that connects to Grafana instances, captures panel images, evaluates thresholds, and generates HTML/PDF reports; and a JavaFX desktop UI for dashboard browsing, report configuration, threshold editing, and history viewing. The JavaFX UI calls the service layer directly in-process without HTTP.

Implementation proceeds in layers: project scaffolding → backend core (config, Grafana client, domain models) → threshold engine → report generation pipeline → persistence → REST API → JavaFX project setup → JavaFX UI views → integration wiring.

---

## Tasks

- [x] 1. Backend project scaffolding and configuration binding
  - Initialize a Spring Boot 3.x project with dependencies: `spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-thymeleaf`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`, `h2`, `openhtmltopdf-pdfbox`, `lombok` (optional).
  - Create `application.yaml` with the `grafana.connections` list structure (name, url, token) and H2 datasource config.
  - Implement `GrafanaProperties` `@ConfigurationProperties` record binding the connections list.
  - Write a `@Configuration` class that validates `GrafanaProperties` on startup (non-empty name, valid URL, non-blank token) and registers a named `RestClient` bean per connection pre-configured with base URL and `Authorization: Bearer` header.
  - _Requirements: 1.1, 1.2, 1.5, 11.1, 11.4_

- [x] 2. Domain model and API request/response types
  - [x] 2.1 Implement all Java record types from the design
    - Create records: `DashboardSummary`, `DashboardDetail`, `Panel`, `PanelData`, `PanelImage`, `TimeRange`, `ChecklistItem`, `ChecklistStatus` (enum: PASS, FAIL, NOT_EVALUATED, MANUAL_REVIEW, UNAVAILABLE), `ReportAssemblyRequest`, `ReportRecord`, `ReportMetadata`.
    - Create threshold config records: `ThresholdConfig`, `NumericFixedConfig`, `TableFieldConfig`, `TableValueRef`, `RowKey`, `TextFieldConfig`, `RelativeConfig`, `PanelValueRef`.
    - Create REST request/response records: `ReportGenerationRequest`, `PanelSelection`, `ConnectionStatusResponse`.
    - _Requirements: 5.2, 7.2, 7.3_

  - [ ]* 2.2 Write unit tests for domain model validation
    - Test `ThresholdConfig` polymorphic structure (each type has its sub-config populated).
    - Test `TimeRange` with valid and invalid (start >= end) combinations.
    - _Requirements: 6.2, 6.3_

- [x] 3. Grafana client implementation
  - [x] 3.1 Implement `GrafanaClientImpl`
    - Implement `getConnectionStatuses()`: call `GET /api/health` per connection, return `GrafanaConnectionStatus` list; log warning on non-2xx.
    - Implement `searchDashboards(connectionName)`: call `GET /api/search?type=dash-db`, map response to `List<DashboardSummary>`.
    - Implement `getDashboard(connectionName, uid)`: call `GET /api/dashboards/uid/{uid}`, extract panels array, flatten row-nested panels, map to `DashboardDetail`.
    - Implement `queryPanelData(connectionName, request)`: call Grafana datasource proxy or query API to retrieve panel data; map to `PanelData`.
    - Handle HTTP 401/403 by logging connection name + endpoint and rethrowing a typed `GrafanaAuthException`.
    - Handle non-2xx responses for dashboard search and detail with typed exceptions.
    - _Requirements: 1.3, 1.4, 1.5, 2.1, 2.2, 2.4, 3.1, 3.2, 3.4, 11.1, 11.2_

  - [ ]* 3.2 Write unit tests for `GrafanaClientImpl`
    - Mock `RestClient` responses; test dashboard search returns correct `DashboardSummary` list.
    - Test panel flattening for dashboards with row panels (nested panels extracted).
    - Test 401 response triggers `GrafanaAuthException` with correct connection name logged.
    - Test empty search result returns empty list without error.
    - _Requirements: 2.3, 3.4, 11.2_

- [x] 4. Panel renderer — concurrent image capture
  - [x] 4.1 Implement `PanelRendererImpl`
    - Implement `captureImage(request)`: call `GET /render/d-solo/{dashboardUid}?panelId=...&from=...&to=...&width=800&height=400&tz=UTC` with Bearer token; return `PanelImage` with `pngBytes`.
    - Implement `captureImagesParallel(requests)`: use `Executors.newVirtualThreadPerTaskExecutor()` inside a try-with-resources block; wrap each capture in `CompletableFuture.supplyAsync(...).orTimeout(30, SECONDS).exceptionally(ex -> PanelImage.placeholder(...))`.
    - Implement `PanelImage.placeholder(panelId, errorMessage)` factory returning `available=false` with a 1×1 transparent PNG as `pngBytes`.
    - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.5_

  - [ ]* 4.2 Write unit tests for `PanelRendererImpl`
    - Test successful capture returns `PanelImage` with `available=true` and non-null `pngBytes`.
    - Test non-2xx response returns placeholder `PanelImage` with `available=false`.
    - Test timeout (mock slow response) returns placeholder within ~30 s.
    - Test parallel capture: all futures complete even when one fails.
    - _Requirements: 4.3, 4.4, 4.5_

- [x] 5. Threshold strategy engine
  - [x] 5.1 Define `ThresholdStrategy` interface and `ThresholdStrategyAdapter`
    - Create `ThresholdStrategy` interface with `evaluate(PanelData, ThresholdConfig, ReportContext)` and `strategyType()`.
    - Create `ReportContext` holding `Map<Integer, PanelData>` keyed by panel ID.
    - Create `ThresholdStrategyAdapter` with a `Map<String, ThresholdStrategy>` registry; `evaluate()` delegates to the matching strategy; throws `UnsupportedStrategyException` for unknown types.
    - _Requirements: 5.2_

  - [x] 5.2 Implement `NumericFixedThresholdStrategy`
    - Extract scalar `rawValue` from `PanelData`; parse as `Double`.
    - Apply operator (GT, LT, EQ, NEQ, GTE, LTE) against `NumericFixedConfig.threshold`.
    - Return `PASS` or `FAIL`; return `MANUAL_REVIEW` if `rawValue` cannot be parsed as numeric.
    - _Requirements: 5.2a, 5.3, 5.4_

  - [ ]* 5.3 Write property test for `NumericFixedThresholdStrategy`
    - **Property 1: Operator symmetry** — for any numeric value `v` and threshold `t`, `GT(v,t) == !LTE(v,t)` and `LT(v,t) == !GTE(v,t)`.
    - **Validates: Requirements 5.2a, 5.3, 5.4**

  - [x] 5.4 Implement `TableValueResolver`
    - Implement cell-by-row-index resolution: `tableRows.get(rowIndex).get(columnName)`.
    - Implement cell-by-row-key resolution: find first row where `row.get(keyColumn).equals(keyValue)`, return `columnName` value.
    - Implement aggregation: MAX, MIN, AVG over a column (parse cells as `Double`).
    - Implement `ALL_CELLS_EQUAL`: return `PASS` if every cell equals target, else `FAIL`.
    - Implement `ANY_CELL_MATCHES`: return `PASS` if at least one cell satisfies `operator(cell, target)`.
    - Return descriptive `ResolutionError` when panel ID, column, or row key is absent.
    - _Requirements: 5.2b_

  - [ ]* 5.5 Write property test for `TableValueResolver`
    - **Property 2: Aggregation consistency** — `MAX(col) >= AVG(col) >= MIN(col)` for any non-empty numeric column.
    - **Validates: Requirements 5.2b**

  - [x] 5.6 Implement `TableFieldThresholdStrategy`
    - Use `TableValueResolver` to resolve source and target values from `ReportContext`.
    - Apply operator between resolved source and target.
    - Return `FAIL` with `resolutionError` when resolver returns an error.
    - _Requirements: 5.2b, 5.3, 5.4_

  - [ ]* 5.7 Write unit tests for `TableFieldThresholdStrategy`
    - Test cross-panel reference: source from panel A, target from panel B, both in `ReportContext`.
    - Test missing panel ID returns `FAIL` with descriptive `resolutionError`.
    - Test `ALL_CELLS_EQUAL` returns `PASS` when all cells match, `FAIL` otherwise.
    - Test `ANY_CELL_MATCHES` returns `PASS` when at least one cell matches.
    - _Requirements: 5.2b, 5.4_

  - [x] 5.8 Implement `TextFieldThresholdStrategy`
    - Extract `textContent` from `PanelData`.
    - Apply match type: EQUALS (`String.equals`), CONTAINS (`String.contains`), REGEX (`Pattern.matches`).
    - Return `PASS` or `FAIL`.
    - _Requirements: 5.2c, 5.3, 5.4_

  - [x] 5.9 Implement `RelativeComparisonThresholdStrategy`
    - Resolve `valueA` and `valueB` from `ReportContext` using `fieldPath` (simple dot-notation JSON path or direct `rawValue`).
    - Apply operator between the two resolved values.
    - Return `PASS` or `FAIL`; return `FAIL` with error if either panel is absent.
    - _Requirements: 5.2d, 5.3, 5.4_

  - [ ]* 5.10 Write unit tests for threshold strategy edge cases
    - Test `NOT_EVALUATED` returned when `ThresholdConfig` is null (no strategy configured).
    - Test `MANUAL_REVIEW` returned for unsupported panel type.
    - Test `UNAVAILABLE` propagated when panel image is unavailable and panel data absent.
    - _Requirements: 5.5, 5.6_

- [x] 6. Checkpoint — Ensure all threshold strategy tests pass
  - Ensure all tests pass, ask the user if questions arise.

- [x] 7. Report generator — HTML assembly
  - [x] 7.1 Create Thymeleaf report template
    - Create `report.html` Thymeleaf template under `src/main/resources/templates/`.
    - Template sections: report title, generation timestamp, time range, summary counts (pass/fail/manual-review/not-evaluated/unavailable), checklist items grouped by dashboard.
    - Each checklist item: panel title, panel type, status badge (colour-coded), evaluated value, threshold description, resolution error (if any), panel image (`<img src="data:image/png;base64,..."/>`).
    - _Requirements: 7.2, 7.3, 9.3_

  - [x] 7.2 Implement `ReportGeneratorImpl`
    - Implement `generateHtml(ReportAssemblyRequest)`: group `ChecklistItem` list by `dashboardUid`, encode each `PanelImage.pngBytes` as Base64 data URI, render Thymeleaf template to `String`.
    - _Requirements: 7.2, 7.3, 7.4, 9.3_

  - [ ]* 7.3 Write unit tests for `ReportGeneratorImpl`
    - Test HTML output contains report title and generation timestamp.
    - Test checklist items grouped by dashboard with correct section headings.
    - Test placeholder image rendered when `PanelImage.available == false`.
    - Test Base64 data URI present for available panel images.
    - _Requirements: 7.2, 7.3, 9.3_

- [x] 8. PDF renderer
  - [x] 8.1 Implement `PdfRendererImpl`
    - Add `openhtmltopdf-pdfbox` dependency to `pom.xml`/`build.gradle`.
    - Implement `renderPdf(htmlContent)`: use `PdfRendererBuilder` to convert HTML string to `byte[]`; configure base URI for resource resolution.
    - _Requirements: 8.1, 8.2_

  - [ ]* 8.2 Write unit tests for `PdfRendererImpl`
    - Test `renderPdf` returns non-empty `byte[]` for a minimal valid HTML string.
    - Test PDF bytes start with `%PDF` magic bytes.
    - _Requirements: 8.1, 8.2_

- [x] 9. Report history persistence
  - [x] 9.1 Create JPA entities and repository
    - Create `ReportMetadataEntity` JPA entity mapping `report_metadata` table (id, title, generated_at, time_from, time_to, panel_count, pass_count, fail_count, manual_review_count, expires_at).
    - Create `ReportContentEntity` JPA entity mapping `report_content` table (report_id FK, html_content CLOB).
    - Create `ReportMetadataRepository extends JpaRepository<ReportMetadataEntity, String>` with `findAllByOrderByGeneratedAtDesc(Pageable)` and `deleteByExpiresAtBefore(Instant)`.
    - Create `ReportContentRepository extends JpaRepository<ReportContentEntity, String>`.
    - _Requirements: 10.1, 10.2, 10.3, 10.5_

  - [x] 9.2 Implement `ReportHistoryStoreImpl`
    - Implement `saveReport(ReportRecord)`: persist metadata entity + content entity; set `expiresAt = generatedAt + 90 days`; return generated UUID.
    - Implement `findById(id)`: load metadata + content, map to `ReportRecord`.
    - Implement `listMetadata(pageable)`: query metadata repository, map to `Page<ReportMetadata>`.
    - Implement `deleteExpiredReports(cutoff)`: call `deleteByExpiresAtBefore(cutoff)`.
    - _Requirements: 10.1, 10.2, 10.3, 10.5_

  - [x] 9.3 Implement scheduled expiry task
    - Create `@Scheduled(cron = "0 0 0 * * *")` method in a `@Component` that calls `reportHistoryStore.deleteExpiredReports(Instant.now())`.
    - Enable `@EnableScheduling` in the main application class.
    - _Requirements: 10.5_

  - [ ]* 9.4 Write unit tests for `ReportHistoryStoreImpl`
    - Test `saveReport` persists both metadata and content entities.
    - Test `findById` returns `Optional.empty()` for unknown ID.
    - Test `listMetadata` returns results ordered by `generatedAt` descending.
    - Test `deleteExpiredReports` removes only records with `expiresAt` before the cutoff.
    - _Requirements: 10.1, 10.2, 10.3, 10.5_

- [x] 10. Report service orchestration
  - [x] 10.1 Implement `ReportServiceImpl`
    - Implement `generateReport(ReportRequest)`:
      1. Validate `timeRange` (start < end); throw `ValidationException` on failure.
      2. Validate panel count ≤ 50 and dashboard count ≤ 10.
      3. Build `ReportContext` by fetching panel data for all selected panels concurrently.
      4. Call `panelRenderer.captureImagesParallel(requests)`.
      5. Wrap steps 3–4 in `CompletableFuture.allOf(...).get(120, SECONDS)`; throw `ReportTimeoutException` on timeout.
      6. For each panel, call `thresholdStrategyAdapter.evaluate(panelData, threshold, context)`; handle unreachable dashboards by marking panels `UNAVAILABLE`.
      7. Call `reportGenerator.generateHtml(assemblyRequest)`.
      8. Call `reportHistoryStore.saveReport(record)`.
      9. Return `ReportResult` with HTML content and report ID.
    - Implement `getReportMetadata(id)`, `listReports(pageable)`, `getReportHtml(id)` delegating to `ReportHistoryStore`.
    - _Requirements: 7.1, 7.4, 7.5, 7.6, 9.2, 9.4, 9.5, 10.1, 10.3_

  - [ ]* 10.2 Write unit tests for `ReportServiceImpl`
    - Test validation rejects `timeRange` where start >= end.
    - Test validation rejects request with > 50 panels.
    - Test validation rejects request with > 10 dashboards.
    - Test unreachable dashboard marks all its panels as `UNAVAILABLE` and report continues.
    - Test timeout after 120 s returns `ReportTimeoutException`.
    - _Requirements: 6.2, 6.3, 7.5, 7.6, 9.4, 9.5_

- [x] 11. REST controllers and global error handling
  - [x] 11.1 Implement `ConnectionsController`
    - `GET /api/connections` → call `grafanaClient.getConnectionStatuses()`, map to `List<ConnectionStatusResponse>` (omit tokens).
    - _Requirements: 1.6, 11.3_

  - [x] 11.2 Implement `DashboardsController`
    - `GET /api/connections/{name}/dashboards` → `grafanaClient.searchDashboards(name)`.
    - `GET /api/connections/{name}/dashboards/{uid}` → `grafanaClient.getDashboard(name, uid)`.
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 3.1, 3.2, 3.3, 3.5_

  - [x] 11.3 Implement `ReportsController`
    - `POST /api/reports/generate` → validate request body (`@Valid`), call `reportService.generateReport(request)`, return `ResponseEntity<String>` with `Content-Type: text/html`.
    - `GET /api/reports` → `reportService.listReports(pageable)`, return `Page<ReportMetadata>`.
    - `GET /api/reports/{id}` → `reportService.getReportHtml(id)`, return `ResponseEntity<String>` with `Content-Type: text/html`.
    - `GET /api/reports/{id}/pdf` → call `pdfRenderer.renderPdf(html)`, return `ResponseEntity<byte[]>` with `Content-Type: application/pdf` and `Content-Disposition: attachment; filename="report-{id}.pdf"`.
    - _Requirements: 7.4, 8.1, 8.3, 10.2, 10.3_

  - [x] 11.4 Implement global exception handler
    - Create `@RestControllerAdvice` mapping: `ValidationException` → 400, `GrafanaAuthException` → 502, `ReportTimeoutException` → 504, `ReportNotFoundException` → 404, unhandled `Exception` → 500.
    - All error responses use a structured JSON body `{ "errorCode": "...", "message": "..." }`.
    - Ensure Grafana tokens are never included in error messages or logs.
    - _Requirements: 12.1, 12.3, 11.3_

  - [x] 11.5 Add request logging filter and health endpoint
    - Implement a `OncePerRequestFilter` (or use Actuator's access log) that logs HTTP method, path, status, and duration in structured JSON.
    - Confirm `/actuator/health` (or `/api/health`) returns 200 with service status JSON.
    - _Requirements: 12.2, 12.5_

  - [ ]* 11.6 Write integration tests for REST controllers
    - Use `@SpringBootTest` + `MockMvc`; test `POST /api/reports/generate` with valid body returns 200 HTML.
    - Test `POST /api/reports/generate` with start >= end returns 400 with structured error JSON.
    - Test `GET /api/reports/{id}/pdf` returns `application/pdf` with `Content-Disposition: attachment`.
    - Test `GET /api/connections` does not include token values in response.
    - _Requirements: 6.3, 7.4, 8.3, 11.3, 12.1_

- [x] 12. Checkpoint — Ensure all backend tests pass
  - Ensure all tests pass, ask the user if questions arise.

- [x] 13. JavaFX project setup and Spring context wiring
  - [x] 13.1 Add JavaFX dependencies to `backend/pom.xml`
    - Add `javafx-controls`, `javafx-fxml`, and `javafx-web` (for WebView) dependencies with appropriate version and classifier for the target platform.
    - Add the `javafx-maven-plugin` for running the application.
    - _Requirements: (scaffolding — all desktop UI requirements)_

  - [x] 13.2 Create `GrafanaReporterApp.java` extending `javafx.application.Application`
    - In `init()`, start the Spring Boot application context (`SpringApplication.run(...)`) on the init thread (not the FX thread).
    - In `start(Stage)`, load `main.fxml` via `FXMLLoader`, set `loader.setControllerFactory(springContext::getBean)` so all FXML controllers are Spring-managed `@Component` beans.
    - In `stop()`, close the Spring application context cleanly.
    - Set the primary stage title to "Grafana Reporter" with an initial scene size of 1200×800.
    - _Requirements: 2.5, 5.7, 6.1, 10.4_

  - [x] 13.3 Create the JavaFX directory structure
    - Create `src/main/java/com/liamdn/grafanareporter/ui/controller/` for all FXML controllers.
    - Create `src/main/resources/fxml/` for all FXML layout files.
    - _Requirements: (scaffolding)_

- [x] 14. Main layout and navigation
  - [x] 14.1 Create `main.fxml` with TabPane layout
    - Define a root `BorderPane` with a `TabPane` containing three tabs: Dashboard, Report, History.
    - Each tab loads its content via `<fx:include>` referencing the corresponding FXML file (`dashboard-browser.fxml`, `report-configurator.fxml`, `report-history.fxml`).
    - Include `connection-selector.fxml` in the top area of the `BorderPane` so the connection selector is always visible.
    - _Requirements: 2.5, 10.4_

  - [x] 14.2 Implement `MainController.java`
    - Declare as a Spring `@Component`.
    - Inject child controllers via `@FXML` and coordinate tab switching if needed.
    - _Requirements: 2.5_

  - [x] 14.3 Implement `ConnectionSelectorController.java` and `connection-selector.fxml`
    - Create a `ComboBox<String>` populated with Grafana connection names from `grafanaClient.getConnectionStatuses()` called on a background thread.
    - Display a health status indicator (`Circle` shape: green for healthy, red for unhealthy) next to each connection name.
    - On selection change, notify other controllers of the active connection name.
    - _Requirements: 1.6, 2.5_

- [x] 15. Dashboard browser and panel selection
  - [x] 15.1 Implement `DashboardBrowserController.java` and `dashboard-browser.fxml`
    - Inject `GrafanaClient` via Spring constructor injection.
    - Create a `TextField` for search/filter and a `ListView<DashboardSummary>` displaying dashboard title, folder, and tags.
    - On connection change, load dashboards on a background `Task` thread and update the `ListView` on the FX thread.
    - Filter the list as the user types in the search `TextField`.
    - On dashboard selection, load the panel list for that dashboard.
    - _Requirements: 2.1, 2.2, 2.3, 2.5_

  - [x] 15.2 Implement `PanelListController.java` and `panel-list.fxml`
    - Create a `TableView<Panel>` with columns: checkbox (for selection), title, type, supported.
    - Disable the checkbox for panels with `supported=false`; show a tooltip explaining unsupported types.
    - On checkbox toggle, add/remove the panel from the report configuration (managed by `ReportConfiguratorController`).
    - Fetch `DashboardDetail` via `grafanaClient.getDashboard(connectionName, uid)` on a background thread.
    - _Requirements: 3.1, 3.2, 3.3, 3.5, 5.7_

- [x] 16. Report configurator
  - [x] 16.1 Implement `ReportConfiguratorController.java` and `report-configurator.fxml`
    - Maintain an `ObservableList<PanelSelection>` of selected panels.
    - Display selected panels in a `ListView` or `TableView` with columns: dashboard, panel title, threshold strategy, remove button.
    - Provide a report title `TextField`.
    - Include a "Generate Report" `Button` that is disabled when no panels are selected or the time range is invalid.
    - On "Generate Report" click, build a `ReportAssemblyRequest` and call `reportService.generateReport(request)` on a background `Task` thread; show a `ProgressIndicator` during generation; on success, display the HTML in the Report Viewer; on failure, show an `Alert.ERROR` dialog.
    - _Requirements: 5.7, 6.1, 7.1, 9.1, 9.2, 9.4_

  - [x] 16.2 Implement `ThresholdEditorController.java` and `threshold-editor.fxml`
    - Create a `ComboBox<String>` for strategy type selection: "None", "NUMERIC_FIXED", "TABLE_FIELD", "TEXT_FIELD", "RELATIVE".
    - On strategy type change, dynamically swap the sub-pane to show the matching form controls.
    - **Numeric Fixed form**: `TextField` for threshold value, `ComboBox<String>` for operator (GT, LT, EQ, NEQ, GTE, LTE).
    - **Table Field form**: `ComboBox` for source ref type (CELL / AGGREGATION / FIXED_VALUE), `TextField` for panel ID, column name, row index/key; same for target; `ComboBox` for operator (hidden when source aggregation is ALL_CELLS_EQUAL).
    - **Text Field form**: `TextField` for value, `ComboBox<String>` for match type (EQUALS, CONTAINS, REGEX).
    - **Relative Comparison form**: `TextField` for panel ID A, field path A, panel ID B, field path B; `ComboBox` for operator.
    - On any field change, update the `ThresholdConfig` on the corresponding `PanelSelection`.
    - _Requirements: 5.2a, 5.2b, 5.2c, 5.2d, 5.7_

- [x] 17. Time range picker
  - Implement `TimeRangePickerController.java` and `time-range-picker.fxml`:
    - Two `DatePicker` controls for start and end dates, plus two `TextField` controls for time (HH:mm format).
    - Preset `Button`s: "Last 1 hour", "Last 6 hours", "Last 24 hours", "Last 7 days" — each sets the from/to fields relative to `Instant.now()`.
    - On any change, combine date + time into `Instant` values and update the `TimeRange` on the report configuration.
    - Display an inline validation error `Label` (red text) when start >= end.
    - _Requirements: 6.1, 6.2, 6.3, 6.5_

- [x] 18. Report viewer and PDF export
  - [x] 18.1 Implement `ReportViewerController.java` and `report-viewer.fxml`
    - Create a `WebView` control that displays the generated HTML report via `webView.getEngine().loadContent(html)`.
    - Accept HTML content either from a fresh report generation result or from loading a past report by ID via `reportService.getReportHtml(id)`.
    - _Requirements: 7.2, 7.3, 7.4_

  - [x] 18.2 Implement PDF download button
    - Add a "Download PDF" `Button` in the report viewer layout.
    - On click, open a `FileChooser` dialog with a PDF extension filter and initial filename `report-{id}.pdf`.
    - On background `Task` thread, call `pdfRenderer.renderPdf(htmlContent)` to get `byte[]`, then write to the chosen file.
    - On success, show an `Alert.INFORMATION` confirmation. On failure, show an `Alert.ERROR` indicating PDF export is unavailable.
    - _Requirements: 8.1, 8.2, 8.4, 8.5_

- [x] 19. Report history
  - Implement `ReportHistoryController.java` and `report-history.fxml`:
    - Create a `TableView<ReportMetadata>` with columns: title, generation timestamp, time range (from–to), pass count, fail count, manual review count.
    - Load report metadata via `reportService.listReports(pageable)` on a background thread; populate the table on the FX thread.
    - Add "Previous" and "Next" `Button`s for pagination.
    - On row double-click or a "View" button, load the full HTML report via `reportService.getReportHtml(id)` and display it in the Report Viewer tab.
    - _Requirements: 10.1, 10.2, 10.3, 10.4_

- [x] 20. Error handling
  - Implement a consistent `Alert` dialog pattern across all JavaFX controllers for service call failures:
    - All service layer calls use the `Task` pattern with `setOnFailed` handlers.
    - `GrafanaAuthException` → `Alert.ERROR` with message "Grafana authentication failed. Check your API token."
    - `ReportTimeoutException` → `Alert.ERROR` informing the user that report generation exceeded the timeout.
    - `ReportNotFoundException` → `Alert.WARNING` with message indicating the report was not found.
    - `ValidationException` → `Alert.WARNING` with the validation error details.
    - Generic exceptions → `Alert.ERROR` with the exception message.
    - Ensure Grafana tokens are never included in any error message shown to the user.
  - Validate panel count ≤ 50 and dashboard count ≤ 10 before enabling the "Generate Report" button; show `Alert.WARNING` if limits are exceeded.
  - _Requirements: 7.5, 7.6, 8.4, 12.4_

- [x] 21. Final checkpoint — Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

---

## Notes

- Tasks marked with `*` are optional and can be skipped for a faster MVP.
- Each task references specific requirements for traceability.
- Checkpoints at tasks 6, 12, and 21 ensure incremental validation.
- Property tests (tasks 5.3, 5.5) validate universal correctness properties of the threshold engine.
- Unit tests validate specific examples and edge cases.
- The backend uses Java 21 virtual threads for concurrent panel image capture (task 4).
- The JavaFX desktop UI calls the service layer directly in-process (no HTTP); all service calls run on background `Task` threads with UI updates on the FX Application Thread.
- The REST API endpoints remain available for external integrations but are not used by the desktop UI.
