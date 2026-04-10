package com.liamdn.grafanareporter.threshold;

public class ResolvedValue {

    private final Object value;
    private final String error;

    private ResolvedValue(Object value, String error) {
        this.value = value;
        this.error = error;
    }

    public static ResolvedValue success(Object value) {
        return new ResolvedValue(value, null);
    }

    public static ResolvedValue error(String error) {
        return new ResolvedValue(null, error);
    }

    public Object getValue() {
        return value;
    }

    public String getError() {
        return error;
    }

    public boolean hasError() {
        return error != null;
    }
}
