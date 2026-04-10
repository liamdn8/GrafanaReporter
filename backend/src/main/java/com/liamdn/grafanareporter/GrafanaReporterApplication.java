package com.liamdn.grafanareporter;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class GrafanaReporterApplication {
    public static void main(String[] args) {
        SpringApplication.run(GrafanaReporterApplication.class, args);
    }
}
