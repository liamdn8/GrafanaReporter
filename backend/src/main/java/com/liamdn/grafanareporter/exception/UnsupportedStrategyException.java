package com.liamdn.grafanareporter.exception;

public class UnsupportedStrategyException extends RuntimeException {

    private final String strategyType;

    public UnsupportedStrategyException(String strategyType) {
        super(String.format("Unsupported threshold strategy type: '%s'", strategyType));
        this.strategyType = strategyType;
    }

    public String getStrategyType() {
        return strategyType;
    }
}
