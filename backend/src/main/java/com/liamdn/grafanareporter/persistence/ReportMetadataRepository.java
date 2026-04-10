package com.liamdn.grafanareporter.persistence;

import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ReportMetadataRepository extends JpaRepository<ReportMetadataEntity, String> {

    Page<ReportMetadataEntity> findAllByOrderByGeneratedAtDesc(Pageable pageable);

    void deleteByExpiresAtBefore(Instant cutoff);
}
