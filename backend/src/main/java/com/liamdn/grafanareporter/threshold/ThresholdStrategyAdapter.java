package com.liamdn.grafanareporter.threshold;

import com.liamdn.grafanareporter.exception.UnsupportedStrategyException;
import com.liamdn.grafanareporter.model.ChecklistStatus;
import com.liamdn.grafanareporter.model.PanelData;
import com.liamdn.grafanareporter.model.ThresholdConfig;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class ThresholdStrategyAdapter {

    private final Map<String, ThresholdStrategy> registry;

    public ThresholdStrategyAdapter(List<ThresholdStrategy> strategies) {
        this.registry = strategies.stream()
                .collect(Collectors.toMap(ThresholdStrategy::strategyType, Function.identity()));
    }

    public ChecklistStatus evaluate(PanelData panelData, ThresholdConfig config, ReportContext context) {
        if (config == null) {
            return ChecklistStatus.NOT_EVALUATED;
        }

        String type = config.getType();
        ThresholdStrategy strategy = registry.get(type);
        if (strategy == null) {
            throw new UnsupportedStrategyException(type);
        }

        return strategy.evaluate(panelData, config, context);
    }
}
