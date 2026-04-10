package com.liamdn.grafanareporter.persistence;

import com.liamdn.grafanareporter.model.ReportMetadata;
import com.liamdn.grafanareporter.model.ReportRecord;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ReportHistoryStore {

    String saveReport(ReportRecord record);

    Optional<ReportRecord> findById(String reportId);

    Page<ReportMetadata> listMetadata(Pageable pageable);

    void deleteExpiredReports(Instant cutoff);
}
