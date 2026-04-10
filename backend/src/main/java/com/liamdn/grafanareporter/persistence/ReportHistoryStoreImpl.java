package com.liamdn.grafanareporter.persistence;

import com.liamdn.grafanareporter.model.ReportMetadata;
import com.liamdn.grafanareporter.model.ReportRecord;
import com.liamdn.grafanareporter.model.TimeRange;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReportHistoryStoreImpl implements ReportHistoryStore {

    private final ReportMetadataRepository metadataRepository;
    private final ReportContentRepository contentRepository;

    @Override
    @Transactional
    public String saveReport(ReportRecord record) {
        String id = UUID.randomUUID().toString();
        Instant expiresAt = record.getGeneratedAt().plus(90, ChronoUnit.DAYS);

        ReportMetadataEntity metadata = new ReportMetadataEntity(
                id,
                record.getTitle(),
                record.getGeneratedAt(),
                record.getTimeRange().getFrom(),
                record.getTimeRange().getTo(),
                record.getPanelCount(),
                record.getPassCount(),
                record.getFailCount(),
                record.getManualReviewCount(),
                expiresAt
        );
        metadataRepository.save(metadata);

        ReportContentEntity content = new ReportContentEntity(id, record.getHtmlContent());
        contentRepository.save(content);

        return id;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ReportRecord> findById(String reportId) {
        return metadataRepository.findById(reportId).map(metadata -> {
            String htmlContent = contentRepository.findById(reportId)
                    .map(ReportContentEntity::getHtmlContent)
                    .orElse(null);

            ReportRecord record = new ReportRecord();
            record.setId(metadata.getId());
            record.setTitle(metadata.getTitle());
            record.setGeneratedAt(metadata.getGeneratedAt());
            record.setTimeRange(new TimeRange(metadata.getTimeFrom(), metadata.getTimeTo()));
            record.setPanelCount(metadata.getPanelCount());
            record.setPassCount(metadata.getPassCount());
            record.setFailCount(metadata.getFailCount());
            record.setManualReviewCount(metadata.getManualReviewCount());
            record.setHtmlContent(htmlContent);
            record.setExpiresAt(metadata.getExpiresAt());
            return record;
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReportMetadata> listMetadata(Pageable pageable) {
        return metadataRepository.findAllByOrderByGeneratedAtDesc(pageable)
                .map(entity -> new ReportMetadata(
                        entity.getId(),
                        entity.getTitle(),
                        entity.getGeneratedAt(),
                        new TimeRange(entity.getTimeFrom(), entity.getTimeTo()),
                        entity.getPanelCount(),
                        entity.getPassCount(),
                        entity.getFailCount(),
                        entity.getManualReviewCount()
                ));
    }

    @Override
    @Transactional
    public void deleteExpiredReports(Instant cutoff) {
        metadataRepository.deleteByExpiresAtBefore(cutoff);
    }
}
