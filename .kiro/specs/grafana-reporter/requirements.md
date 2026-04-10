# Requirements Document

## Introduction

The Grafana Reporter is a JavaFX desktop application backed by Spring Boot that auto-generates checklist-style reports by reading Grafana dashboards. The application starts a Spring context and a JavaFX window within a single process. The backend service layer connects to one or more Grafana instances, fetches dashboard metadata and panel data, captures panel images, and evaluates each panel against configurable pass/fail criteria. The JavaFX desktop UI calls the service layer directly (in-process, no HTTP) to let users select dashboards, configure report parameters, and download or view the generated HTML/PDF reports. The REST API endpoints remain available for external integrations but are not used by the desktop UI. Panel images are embedded in reports as visual evidence for each checklist item's status.

---

## Glossary

- **Grafana_Client**: The backend component responsible for communicating with the Grafana HTTP API.
- **Dashboard**: A Grafana dashboard identified by a unique UID, containing one or more panels.
- **Panel**: A single visualization unit within a Grafana dashboard (e.g., graph, stat, table, gauge, text).
- **Panel_Image**: A PNG screenshot of a Grafana panel rendered via the Grafana rendering API.
- **Checklist_Item**: A single pass/fail evaluation entry in a report, corresponding to one panel or a group of panels.
- **Report**: A structured document (HTML or PDF) containing checklist items, their statuses, and associated panel images.
- **Report_Generator**: The backend component that assembles checklist items and panel images into a Report.
- **Report_Service**: The backend service layer that orchestrates fetching, evaluation, and report generation.
- **Threshold**: A user-configurable boundary used to determine pass/fail status for a panel value; may be a fixed numeric value or a relative comparison between two values.
- **Threshold_Strategy**: An interchangeable evaluation component implementing a specific threshold logic (e.g., numeric comparison, table field comparison, text field comparison, relative comparison).
- **Panel_Renderer**: The backend component responsible for capturing panel images independently, without relying on any external rendering plugin.
- **Datasource**: A Grafana-configured data backend (e.g., Prometheus, InfluxDB) from which panel data is queried.
- **Time_Range**: A start and end timestamp pair used to scope panel data queries.
- **User**: A person interacting with the JavaFX desktop application to configure and generate reports.
- **Desktop_UI**: The JavaFX desktop application through which Users interact with the system. The Desktop_UI calls the service layer directly in-process without HTTP requests.
- **API_Server**: The Spring Boot application exposing REST endpoints for external integrations. The Desktop_UI does not use these endpoints.
- **PDF_Renderer**: The backend component that converts an HTML Report into a PDF document.
- **Config**: Application-level configuration holding Grafana connection details, credentials, and default thresholds.

---

## Requirements

### Requirement 1: Grafana Connection Configuration

**User Story:** As a developer, I want to define Grafana connection details in `application.yaml`, so that the application can connect to one or more Grafana instances without runtime configuration.

#### Acceptance Criteria

1. THE API_Server SHALL read Grafana connection details (base URL and API token or service account token) from the `application.yaml` configuration file at startup.
2. THE Config SHALL support one or more named Grafana connections, each with a unique name, base URL, and authentication token.
3. WHEN the API_Server starts, THE Grafana_Client SHALL validate each configured connection by calling the Grafana health endpoint and log a warning for any connection that fails.
4. IF a configured Grafana connection's health endpoint returns a non-2xx response at startup, THEN THE API_Server SHALL log an error describing the connectivity failure but SHALL continue starting.
5. WHERE an API token or service account token is provided in Config, THE Grafana_Client SHALL include it as a Bearer token in all requests to that Grafana instance.
6. THE API_Server SHALL expose an endpoint that returns the list of configured Grafana connection names and their health status, without exposing authentication tokens.

---

### Requirement 2: Dashboard Discovery

**User Story:** As a User, I want to browse available dashboards from a connected Grafana instance, so that I can select which dashboards to include in a report.

#### Acceptance Criteria

1. WHEN a User requests the dashboard list for a named connection, THE Grafana_Client SHALL query the Grafana search API and return all accessible dashboards.
2. THE API_Server SHALL return each dashboard's UID, title, folder name, and tags.
3. WHEN the Grafana search API returns zero results, THE API_Server SHALL return an empty list without an error.
4. IF the Grafana search API returns a non-2xx response, THEN THE API_Server SHALL return an error indicating the dashboard list could not be retrieved.
5. THE Desktop_UI SHALL display the dashboard list with title, folder, and tag information to the User in a JavaFX ListView or TableView control.

---

### Requirement 3: Panel Discovery

**User Story:** As a User, I want to see all panels within a selected dashboard, so that I can understand what data is available for the report.

#### Acceptance Criteria

1. WHEN a User selects a dashboard by UID, THE Grafana_Client SHALL fetch the dashboard JSON and extract all panels including nested panels within rows.
2. THE API_Server SHALL return each panel's ID, title, type, and description for the selected dashboard.
3. THE API_Server SHALL support the following panel types: graph, timeseries, stat, gauge, bar gauge, table, text, and pie chart.
4. WHEN a dashboard contains row panels, THE Grafana_Client SHALL flatten the panel list and include all child panels.
5. IF a panel type is not in the supported list, THEN THE API_Server SHALL include the panel in the response with its type marked as "unsupported".

---

### Requirement 4: Panel Image Capture

**User Story:** As a User, I want panel images included in the report, so that I can visually verify the state of each metric at the time the report was generated.

#### Acceptance Criteria

1. WHEN a report is generated, THE Panel_Renderer SHALL capture a PNG image for each selected panel using the Grafana panel PNG endpoint with the specified Time_Range, without relying on any external Grafana Image Renderer plugin.
2. THE Panel_Renderer SHALL capture panel images at a minimum resolution of 800×400 pixels.
3. IF the Grafana panel PNG endpoint returns a non-2xx response for a panel, THEN THE Report_Generator SHALL include a placeholder image and mark the panel image as unavailable in the Report.
4. WHEN panel images are captured, THE Panel_Renderer SHALL capture them concurrently to reduce total report generation time.
5. THE Panel_Renderer SHALL apply a per-panel image capture timeout of 30 seconds, after which THE Panel_Renderer SHALL treat the capture as failed.

---

### Requirement 5: Checklist Evaluation

**User Story:** As a User, I want each panel to be evaluated against configurable thresholds, so that the report clearly shows which metrics are passing or failing.

#### Acceptance Criteria

1. THE Report_Service SHALL evaluate each selected panel using a Threshold_Strategy selected by the User, producing a pass or fail status for the corresponding Checklist_Item.
2. THE Report_Service SHALL support the following Threshold_Strategy types, implemented using an adapter/strategy pattern to allow new strategies to be added without modifying existing evaluation logic:
   a. **Numeric fixed threshold**: compare a panel's numeric value against a user-provided fixed threshold value using a configurable operator (e.g., greater than, less than, equal to).
   b. **Table field comparison**: evaluate a source value derived from a table panel against a target value, where both source and target are expressed as either a single cell reference or a column aggregation, and the comparison uses a configurable operator (greater than, less than, equal to, not equal to). The Threshold_Strategy SHALL accept a configuration with the following structure:
      - **Source**: one of:
        - A single cell, identified by panel ID, column name, and either a zero-based row index or a row key (a column name and matching cell value used to locate the row); the panel ID MAY refer to a different table panel than the target.
        - A column aggregation applied to a named column within a specified panel ID, using one of the following aggregation functions:
          - `max(column)` — the maximum numeric value in the column
          - `min(column)` — the minimum numeric value in the column
          - `avg(column)` — the arithmetic mean of all numeric values in the column
          - `all-cells-equal` — resolves to a boolean pass only if every cell in the column equals the target value; no numeric comparison operator is applied
          - `any-cell-matches` — resolves to a boolean pass if at least one cell in the column satisfies the comparison against the target value
      - **Target**: one of:
        - A fixed threshold value (numeric or string literal)
        - A single cell reference (panel ID, column name, and row index or row key)
        - A column aggregation (panel ID, column name, and one of the aggregation functions listed above)
      - **Operator**: the comparison operator applied between the resolved source and target values; SHALL be one of: greater than, less than, equal to, not equal to; the operator is not applied when the source aggregation function is `all-cells-equal` (pass/fail is determined solely by cell equality) or `any-cell-matches` (the operator is applied per-cell against the target).
      - WHEN the source or target references a panel ID, THE Report_Service SHALL resolve that panel's table data from the set of panels included in the current report generation request.
      - IF a referenced panel ID, column name, or row key does not exist in the fetched panel data, THEN THE Report_Service SHALL assign a "fail" status to the corresponding Checklist_Item and include a descriptive resolution error in the Checklist_Item.
   c. **Text field comparison**: evaluate the text content of a text panel against a user-provided string value using a configurable match type (e.g., equals, contains, matches regex).
   d. **Relative comparison**: compare two panel values to each other (e.g., value A is greater than value B) without a fixed threshold.
3. WHEN a Threshold_Strategy evaluation results in the condition being met, THE Report_Service SHALL assign a "pass" status to the corresponding Checklist_Item.
4. WHEN a Threshold_Strategy evaluation results in the condition not being met, THE Report_Service SHALL assign a "fail" status to the corresponding Checklist_Item.
5. IF no Threshold_Strategy is configured for a panel, THEN THE Report_Service SHALL assign a "not evaluated" status to the corresponding Checklist_Item.
6. WHERE a panel type is not supported by any configured Threshold_Strategy, THE Report_Service SHALL assign a "manual review" status to the corresponding Checklist_Item.
7. THE Desktop_UI SHALL allow the User to select a Threshold_Strategy type and configure its parameters for each selected panel before generating the report, using JavaFX form controls (ComboBox, TextField, Spinner).

---

### Requirement 6: Time Range Selection

**User Story:** As a User, I want to specify a time range for the report, so that the panel data and images reflect the period I am interested in.

#### Acceptance Criteria

1. THE Desktop_UI SHALL provide a time range picker allowing the User to specify a start and end timestamp for the report, using JavaFX DatePicker and time input controls.
2. WHEN a Time_Range is submitted, THE API_Server SHALL validate that the start timestamp is earlier than the end timestamp.
3. IF the start timestamp is equal to or later than the end timestamp, THEN THE API_Server SHALL return a validation error and reject the report generation request.
4. THE Grafana_Client SHALL pass the Time_Range as `from` and `to` query parameters in all panel data and image requests.
5. THE Desktop_UI SHALL offer preset Time_Range options: last 1 hour, last 6 hours, last 24 hours, last 7 days, and custom range.

---

### Requirement 7: Report Generation

**User Story:** As a User, I want to generate a report combining checklist results and panel images, so that I have a single document summarizing the health of my dashboards.

#### Acceptance Criteria

1. WHEN a User submits a report generation request with selected panels, thresholds, and a Time_Range, THE Report_Service SHALL orchestrate panel data fetching, image capture, and checklist evaluation.
2. THE Report_Generator SHALL produce an HTML Report containing: report title, generation timestamp, Time_Range, a summary of pass/fail/manual-review counts, and one Checklist_Item per selected panel.
3. EACH Checklist_Item in the Report SHALL contain: panel title, panel type, pass/fail/manual-review/not-evaluated status, the evaluated value (if available), the configured Threshold (if set), and the Panel_Image.
4. WHEN report generation is complete, THE API_Server SHALL return the Report as an HTML document in the response body.
5. THE Report_Generator SHALL complete report generation within 120 seconds for reports containing up to 50 panels.
6. WHEN report generation exceeds 120 seconds, THE API_Server SHALL return a timeout error to the caller, and THE Desktop_UI SHALL display a JavaFX Alert dialog informing the User of the timeout.

---

### Requirement 8: PDF Export

**User Story:** As a User, I want to download the report as a PDF, so that I can share or archive it outside the application.

#### Acceptance Criteria

1. WHEN a User requests PDF export of a generated Report, THE PDF_Renderer SHALL convert the HTML Report to a PDF document.
2. THE PDF_Renderer SHALL preserve panel images, checklist statuses, and layout when converting HTML to PDF.
3. WHEN PDF conversion is complete, THE API_Server SHALL return the PDF as a downloadable file with the `Content-Disposition: attachment` header.
4. IF PDF conversion fails, THEN THE API_Server SHALL return an error and THE Desktop_UI SHALL display a JavaFX Alert dialog informing the User that PDF export is unavailable.
5. THE Desktop_UI SHALL provide a "Download PDF" button that triggers PDF generation via the service layer and opens a JavaFX FileChooser dialog for the User to save the file.

---

### Requirement 9: Multi-Dashboard Reports

**User Story:** As a User, I want to include panels from multiple dashboards in a single report, so that I can get a consolidated view across different monitoring areas.

#### Acceptance Criteria

1. THE Desktop_UI SHALL allow the User to select panels from more than one Dashboard for inclusion in a single Report.
2. WHEN panels from multiple Dashboards are selected, THE Report_Service SHALL fetch data and images for all selected panels before assembling the Report.
3. THE Report_Generator SHALL group Checklist_Items by Dashboard in the Report, displaying the Dashboard title as a section heading.
4. THE API_Server SHALL support report generation requests containing panels from up to 10 distinct Dashboards simultaneously.
5. IF a Dashboard becomes unreachable during report generation, THEN THE Report_Service SHALL mark all Checklist_Items from that Dashboard as "unavailable" and continue generating the Report with the remaining Dashboards.

---

### Requirement 10: Report History

**User Story:** As a User, I want to view previously generated reports, so that I can compare current and past dashboard states.

#### Acceptance Criteria

1. WHEN a Report is successfully generated, THE API_Server SHALL persist the Report metadata (title, generation timestamp, Time_Range, panel count, pass/fail summary) to a persistent store.
2. THE API_Server SHALL expose an endpoint that returns a paginated list of past Report metadata records, ordered by generation timestamp descending.
3. WHEN a User requests a past Report by its identifier, THE API_Server SHALL return the full HTML Report content.
4. THE Desktop_UI SHALL display a report history list in a JavaFX TableView showing title, generation timestamp, and pass/fail summary for each past Report.
5. THE API_Server SHALL retain Report records for a minimum of 90 days before they are eligible for deletion.

---

### Requirement 11: Authentication and Authorization

**User Story:** As a developer, I want the application to authenticate to Grafana using API tokens or service accounts, so that the backend can securely access Grafana data without a separate user login system.

#### Acceptance Criteria

1. THE Grafana_Client SHALL authenticate all requests to Grafana using a Bearer token sourced from the `application.yaml` Config (either a Grafana API token or a service account token).
2. IF a Grafana API request returns HTTP 401 or HTTP 403, THEN THE Grafana_Client SHALL log the authentication failure with the connection name and endpoint, and THE API_Server SHALL return an error indicating the Grafana authentication failed.
3. THE API_Server SHALL not expose Grafana authentication tokens in any API response, log output, or error message returned to external callers.
4. THE Config SHALL support one authentication token per named Grafana connection, accepting both Grafana API tokens and service account tokens interchangeably as Bearer tokens.
5. WHEN a Grafana service account token is used, THE Grafana_Client SHALL include it as a Bearer token in all requests to that Grafana instance, identical to API token handling.

---

### Requirement 12: Error Handling and Observability

**User Story:** As a developer, I want the application to handle errors gracefully and emit structured logs, so that issues can be diagnosed quickly in production.

#### Acceptance Criteria

1. WHEN an unhandled exception occurs in the API_Server, THE API_Server SHALL return an HTTP 500 response with a structured JSON error body containing an error code and a human-readable message.
2. THE API_Server SHALL emit structured JSON logs for every inbound request, including HTTP method, path, response status code, and duration in milliseconds.
3. WHEN a Grafana_Client request fails, THE API_Server SHALL log the failure with the Grafana connection name, endpoint URL, HTTP status code, and error message.
4. THE Desktop_UI SHALL display a user-friendly error message in a JavaFX Alert dialog WHEN a service layer call fails or WHEN the API_Server returns a 4xx or 5xx response to an external caller.
5. THE API_Server SHALL expose a `/health` endpoint that returns HTTP 200 and a JSON body indicating service status.
