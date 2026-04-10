package com.liamdn.grafanareporter.exception;

public class ReportTimeoutException extends RuntimeException {

    public ReportTimeoutException(String message) {
        super(message);
    }

    public ReportTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
