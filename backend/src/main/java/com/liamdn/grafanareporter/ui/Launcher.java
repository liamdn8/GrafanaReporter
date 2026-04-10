package com.liamdn.grafanareporter.ui;

/**
 * Non-JavaFX entry point that delegates to GrafanaReporterApp.
 * <p>
 * JavaFX's Application.launch() performs a module-system check that fails
 * when running from a fat JAR. By using a plain main class that is NOT
 * a subclass of javafx.application.Application, we bypass that check.
 * </p>
 */
public class Launcher {

    public static void main(String[] args) {
        GrafanaReporterApp.main(args);
    }
}
