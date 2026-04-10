package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.TextFieldConfig;
import com.liamdn.grafanareporter.model.ThresholdConfig;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@Component
public class TextFieldThresholdStrategy implements ThresholdStrategy {

    @Override
    public String strategyType() {
        return "TEXT_FIELD";
    }

    @Override
    public ChecklistStatus evaluate(PanelData panelData, ThresholdConfig config, ReportContext context) {
        TextFieldConfig textField = config.getTextField();
        String textContent = panelData.getTextContent();

        if (textContent == null) {
            return ChecklistStatus.MANUAL_REVIEW;
        }

        String matchType = textField.getMatchType();
        String value = textField.getValue();

        boolean matched;
        switch (matchType) {
            case "EQUALS":
                matched = textContent.equals(value);
                break;
            case "CONTAINS":
                matched = textContent.contains(value);
                break;
            case "REGEX":
                try {
                    matched = Pattern.compile(value).matcher(textContent).find();
                } catch (PatternSyntaxException e) {
                    return ChecklistStatus.MANUAL_REVIEW;
                }
                break;
            default:
                throw new IllegalArgumentException("Unknown match type: " + matchType);
        }

        return matched ? ChecklistStatus.PASS : ChecklistStatus.FAIL;
    }
}
