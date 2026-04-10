package com.liamdn.grafanareporter.ui.controller;

import com.liamdn.grafanareporter.model.*;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Controller for the threshold editor form.
 * Dynamically swaps sub-panes based on the selected strategy type
 * and updates the ThresholdConfig on the corresponding PanelSelectionRow.
 */
@Component
public class ThresholdEditorController {

    private static final Logger log = LoggerFactory.getLogger(ThresholdEditorController.class);

    private static final String NONE = "None";
    private static final String NUMERIC_FIXED = "NUMERIC_FIXED";
    private static final String TABLE_FIELD = "TABLE_FIELD";
    private static final String TEXT_FIELD = "TEXT_FIELD";
    private static final String RELATIVE = "RELATIVE";

    // Currently bound panel selection row
    private ReportConfiguratorController.PanelSelectionRow currentRow;

    @FXML private ComboBox<String> strategyTypeCombo;
    @FXML private StackPane formContainer;

    // Numeric Fixed form
    @FXML private GridPane numericFixedPane;
    @FXML private TextField numericThresholdField;
    @FXML private ComboBox<String> numericOperatorCombo;

    // Table Field form
    @FXML private VBox tableFieldPane;
    @FXML private ComboBox<String> sourceRefTypeCombo;
    @FXML private TextField sourcePanelIdField;
    @FXML private TextField sourceColumnField;
    @FXML private TextField sourceRowField;
    @FXML private ComboBox<String> sourceAggregationCombo;
    @FXML private ComboBox<String> targetRefTypeCombo;
    @FXML private TextField targetPanelIdField;
    @FXML private TextField targetColumnField;
    @FXML private TextField targetRowField;
    @FXML private ComboBox<String> targetAggregationCombo;
    @FXML private ComboBox<String> tableOperatorCombo;

    // Text Field form
    @FXML private GridPane textFieldPane;
    @FXML private TextField textValueField;
    @FXML private ComboBox<String> textMatchTypeCombo;

    // Relative Comparison form
    @FXML private GridPane relativePane;
    @FXML private TextField relativePanelIdAField;
    @FXML private TextField relativeFieldPathAField;
    @FXML private TextField relativePanelIdBField;
    @FXML private TextField relativeFieldPathBField;
    @FXML private ComboBox<String> relativeOperatorCombo;

    @FXML
    public void initialize() {
        // Populate strategy type combo
        strategyTypeCombo.setItems(FXCollections.observableArrayList(
                NONE, NUMERIC_FIXED, TABLE_FIELD, TEXT_FIELD, RELATIVE));
        strategyTypeCombo.getSelectionModel().selectFirst();

        // Populate operator combos
        numericOperatorCombo.setItems(FXCollections.observableArrayList("GT", "LT", "EQ", "NEQ", "GTE", "LTE"));
        tableOperatorCombo.setItems(FXCollections.observableArrayList("GT", "LT", "EQ", "NEQ"));
        relativeOperatorCombo.setItems(FXCollections.observableArrayList("GT", "LT", "EQ", "NEQ", "GTE", "LTE"));

        // Populate ref type combos
        sourceRefTypeCombo.setItems(FXCollections.observableArrayList("CELL", "AGGREGATION", "FIXED_VALUE"));
        targetRefTypeCombo.setItems(FXCollections.observableArrayList("CELL", "AGGREGATION", "FIXED_VALUE"));

        // Populate aggregation combos
        sourceAggregationCombo.setItems(FXCollections.observableArrayList(
                "MAX", "MIN", "AVG", "ALL_CELLS_EQUAL", "ANY_CELL_MATCHES"));
        targetAggregationCombo.setItems(FXCollections.observableArrayList(
                "MAX", "MIN", "AVG", "ALL_CELLS_EQUAL", "ANY_CELL_MATCHES"));

        // Populate text match type combo
        textMatchTypeCombo.setItems(FXCollections.observableArrayList("EQUALS", "CONTAINS", "REGEX"));

        // On strategy type change, swap the visible sub-pane
        strategyTypeCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            showFormForStrategy(newVal);
            updateThresholdConfig();
        });

        // Register change listeners on all form fields
        registerFieldListeners();

        // Hide operator when source aggregation is ALL_CELLS_EQUAL
        sourceAggregationCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            boolean hideOperator = "ALL_CELLS_EQUAL".equals(newVal);
            tableOperatorCombo.setVisible(!hideOperator);
            tableOperatorCombo.setManaged(!hideOperator);
            updateThresholdConfig();
        });

        // Initially hide all sub-panes
        showFormForStrategy(NONE);
    }

    /**
     * Set the panel selection row to edit. Called when a panel is selected in the configurator table.
     */
    public void setPanelSelectionRow(ReportConfiguratorController.PanelSelectionRow row) {
        this.currentRow = row;
        if (row == null) {
            strategyTypeCombo.getSelectionModel().select(NONE);
            clearAllFields();
            return;
        }

        ThresholdConfig tc = row.getThresholdConfig();
        if (tc == null || tc.getType() == null) {
            strategyTypeCombo.getSelectionModel().select(NONE);
            clearAllFields();
        } else {
            strategyTypeCombo.getSelectionModel().select(tc.getType());
            populateFieldsFromConfig(tc);
        }
    }

    private void showFormForStrategy(String strategy) {
        numericFixedPane.setVisible(false);
        numericFixedPane.setManaged(false);
        tableFieldPane.setVisible(false);
        tableFieldPane.setManaged(false);
        textFieldPane.setVisible(false);
        textFieldPane.setManaged(false);
        relativePane.setVisible(false);
        relativePane.setManaged(false);

        if (strategy == null) return;

        switch (strategy) {
            case NUMERIC_FIXED:
                numericFixedPane.setVisible(true);
                numericFixedPane.setManaged(true);
                break;
            case TABLE_FIELD:
                tableFieldPane.setVisible(true);
                tableFieldPane.setManaged(true);
                break;
            case TEXT_FIELD:
                textFieldPane.setVisible(true);
                textFieldPane.setManaged(true);
                break;
            case RELATIVE:
                relativePane.setVisible(true);
                relativePane.setManaged(true);
                break;
            default:
                // NONE — all hidden
                break;
        }
    }

    private void registerFieldListeners() {
        // Numeric Fixed
        numericThresholdField.textProperty().addListener((obs, o, n) -> updateThresholdConfig());
        numericOperatorCombo.valueProperty().addListener((obs, o, n) -> updateThresholdConfig());

        // Table Field - source
        sourceRefTypeCombo.valueProperty().addListener((obs, o, n) -> updateThresholdConfig());
        sourcePanelIdField.textProperty().addListener((obs, o, n) -> updateThresholdConfig());
        sourceColumnField.textProperty().addListener((obs, o, n) -> updateThresholdConfig());
        sourceRowField.textProperty().addListener((obs, o, n) -> updateThresholdConfig());
        sourceAggregationCombo.valueProperty().addListener((obs, o, n) -> updateThresholdConfig());

        // Table Field - target
        targetRefTypeCombo.valueProperty().addListener((obs, o, n) -> updateThresholdConfig());
        targetPanelIdField.textProperty().addListener((obs, o, n) -> updateThresholdConfig());
        targetColumnField.textProperty().addListener((obs, o, n) -> updateThresholdConfig());
        targetRowField.textProperty().addListener((obs, o, n) -> updateThresholdConfig());
        targetAggregationCombo.valueProperty().addListener((obs, o, n) -> updateThresholdConfig());
        tableOperatorCombo.valueProperty().addListener((obs, o, n) -> updateThresholdConfig());

        // Text Field
        textValueField.textProperty().addListener((obs, o, n) -> updateThresholdConfig());
        textMatchTypeCombo.valueProperty().addListener((obs, o, n) -> updateThresholdConfig());

        // Relative
        relativePanelIdAField.textProperty().addListener((obs, o, n) -> updateThresholdConfig());
        relativeFieldPathAField.textProperty().addListener((obs, o, n) -> updateThresholdConfig());
        relativePanelIdBField.textProperty().addListener((obs, o, n) -> updateThresholdConfig());
        relativeFieldPathBField.textProperty().addListener((obs, o, n) -> updateThresholdConfig());
        relativeOperatorCombo.valueProperty().addListener((obs, o, n) -> updateThresholdConfig());
    }

    private void updateThresholdConfig() {
        if (currentRow == null) return;

        String strategy = strategyTypeCombo.getValue();
        if (strategy == null || NONE.equals(strategy)) {
            currentRow.setThresholdConfig(null);
            return;
        }

        ThresholdConfig config = new ThresholdConfig();
        config.setType(strategy);

        switch (strategy) {
            case NUMERIC_FIXED:
                config.setNumericFixed(buildNumericFixedConfig());
                break;
            case TABLE_FIELD:
                config.setTableField(buildTableFieldConfig());
                break;
            case TEXT_FIELD:
                config.setTextField(buildTextFieldConfig());
                break;
            case RELATIVE:
                config.setRelative(buildRelativeConfig());
                break;
        }

        currentRow.setThresholdConfig(config);
    }

    private NumericFixedConfig buildNumericFixedConfig() {
        NumericFixedConfig nfc = new NumericFixedConfig();
        try {
            nfc.setThreshold(Double.parseDouble(numericThresholdField.getText()));
        } catch (NumberFormatException e) {
            nfc.setThreshold(0.0);
        }
        nfc.setOperator(numericOperatorCombo.getValue());
        return nfc;
    }

    private TableFieldConfig buildTableFieldConfig() {
        TableFieldConfig tfc = new TableFieldConfig();
        tfc.setSource(buildTableValueRef(sourceRefTypeCombo, sourcePanelIdField, sourceColumnField,
                sourceRowField, sourceAggregationCombo));
        tfc.setTarget(buildTableValueRef(targetRefTypeCombo, targetPanelIdField, targetColumnField,
                targetRowField, targetAggregationCombo));

        // Operator is null when source aggregation is ALL_CELLS_EQUAL
        String sourceAgg = sourceAggregationCombo.getValue();
        if (!"ALL_CELLS_EQUAL".equals(sourceAgg)) {
            tfc.setOperator(tableOperatorCombo.getValue());
        }
        return tfc;
    }

    private TableValueRef buildTableValueRef(ComboBox<String> refTypeCombo, TextField panelIdField,
                                              TextField columnField, TextField rowField,
                                              ComboBox<String> aggregationCombo) {
        TableValueRef ref = new TableValueRef();
        ref.setRefType(refTypeCombo.getValue());
        try {
            ref.setPanelId(Integer.parseInt(panelIdField.getText()));
        } catch (NumberFormatException e) {
            ref.setPanelId(0);
        }
        ref.setColumnName(columnField.getText());

        String rowText = rowField.getText();
        if (rowText != null && !rowText.isBlank()) {
            try {
                ref.setRowIndex(Integer.parseInt(rowText));
            } catch (NumberFormatException e) {
                // Treat as row key value
                ref.setRowKey(new RowKey(columnField.getText(), rowText));
            }
        }

        ref.setAggregation(aggregationCombo.getValue());
        return ref;
    }

    private TextFieldConfig buildTextFieldConfig() {
        TextFieldConfig tfc = new TextFieldConfig();
        tfc.setValue(textValueField.getText());
        tfc.setMatchType(textMatchTypeCombo.getValue());
        return tfc;
    }

    private RelativeConfig buildRelativeConfig() {
        RelativeConfig rc = new RelativeConfig();
        PanelValueRef valueA = new PanelValueRef();
        try {
            valueA.setPanelId(Integer.parseInt(relativePanelIdAField.getText()));
        } catch (NumberFormatException e) {
            valueA.setPanelId(0);
        }
        valueA.setFieldPath(relativeFieldPathAField.getText());

        PanelValueRef valueB = new PanelValueRef();
        try {
            valueB.setPanelId(Integer.parseInt(relativePanelIdBField.getText()));
        } catch (NumberFormatException e) {
            valueB.setPanelId(0);
        }
        valueB.setFieldPath(relativeFieldPathBField.getText());

        rc.setValueA(valueA);
        rc.setValueB(valueB);
        rc.setOperator(relativeOperatorCombo.getValue());
        return rc;
    }

    private void clearAllFields() {
        numericThresholdField.clear();
        numericOperatorCombo.getSelectionModel().clearSelection();
        sourceRefTypeCombo.getSelectionModel().clearSelection();
        sourcePanelIdField.clear();
        sourceColumnField.clear();
        sourceRowField.clear();
        sourceAggregationCombo.getSelectionModel().clearSelection();
        targetRefTypeCombo.getSelectionModel().clearSelection();
        targetPanelIdField.clear();
        targetColumnField.clear();
        targetRowField.clear();
        targetAggregationCombo.getSelectionModel().clearSelection();
        tableOperatorCombo.getSelectionModel().clearSelection();
        textValueField.clear();
        textMatchTypeCombo.getSelectionModel().clearSelection();
        relativePanelIdAField.clear();
        relativeFieldPathAField.clear();
        relativePanelIdBField.clear();
        relativeFieldPathBField.clear();
        relativeOperatorCombo.getSelectionModel().clearSelection();
    }

    private void populateFieldsFromConfig(ThresholdConfig tc) {
        clearAllFields();
        if (tc == null) return;

        switch (tc.getType()) {
            case NUMERIC_FIXED:
                if (tc.getNumericFixed() != null) {
                    numericThresholdField.setText(String.valueOf(tc.getNumericFixed().getThreshold()));
                    numericOperatorCombo.setValue(tc.getNumericFixed().getOperator());
                }
                break;
            case TABLE_FIELD:
                if (tc.getTableField() != null) {
                    populateTableValueRef(tc.getTableField().getSource(), sourceRefTypeCombo,
                            sourcePanelIdField, sourceColumnField, sourceRowField, sourceAggregationCombo);
                    populateTableValueRef(tc.getTableField().getTarget(), targetRefTypeCombo,
                            targetPanelIdField, targetColumnField, targetRowField, targetAggregationCombo);
                    tableOperatorCombo.setValue(tc.getTableField().getOperator());
                }
                break;
            case TEXT_FIELD:
                if (tc.getTextField() != null) {
                    textValueField.setText(tc.getTextField().getValue());
                    textMatchTypeCombo.setValue(tc.getTextField().getMatchType());
                }
                break;
            case RELATIVE:
                if (tc.getRelative() != null) {
                    if (tc.getRelative().getValueA() != null) {
                        relativePanelIdAField.setText(String.valueOf(tc.getRelative().getValueA().getPanelId()));
                        relativeFieldPathAField.setText(tc.getRelative().getValueA().getFieldPath());
                    }
                    if (tc.getRelative().getValueB() != null) {
                        relativePanelIdBField.setText(String.valueOf(tc.getRelative().getValueB().getPanelId()));
                        relativeFieldPathBField.setText(tc.getRelative().getValueB().getFieldPath());
                    }
                    relativeOperatorCombo.setValue(tc.getRelative().getOperator());
                }
                break;
        }
    }

    private void populateTableValueRef(TableValueRef ref, ComboBox<String> refTypeCombo,
                                        TextField panelIdField, TextField columnField,
                                        TextField rowField, ComboBox<String> aggregationCombo) {
        if (ref == null) return;
        refTypeCombo.setValue(ref.getRefType());
        panelIdField.setText(String.valueOf(ref.getPanelId()));
        columnField.setText(ref.getColumnName());
        if (ref.getRowIndex() != null) {
            rowField.setText(String.valueOf(ref.getRowIndex()));
        } else if (ref.getRowKey() != null && ref.getRowKey().getKeyValue() != null) {
            rowField.setText(String.valueOf(ref.getRowKey().getKeyValue()));
        }
        aggregationCombo.setValue(ref.getAggregation());
    }
}
