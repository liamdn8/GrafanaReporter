package com.liamdn.grafanareporter.persistence;

import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ReportExpiryTask {

    private final ReportHistoryStore reportHistoryStore;

    @Scheduled(cron = "0 0 0 * * *")
    public void deleteExpiredReports() {
        log.info("Running scheduled report expiry task");
        reportHistoryStore.deleteExpiredReports(Instant.now());
        log.info("Completed scheduled report expiry task");
    }
}
