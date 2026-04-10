package com.liamdn.grafanareporter.persistence;

import java.time.Instant;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "report_metadata")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReportMetadataEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false)
    private String title;

    @Column(name = "generated_at", nullable = false)
    private Instant generatedAt;

    @Column(name = "time_from", nullable = false)
    private Instant timeFrom;

    @Column(name = "time_to", nullable = false)
    private Instant timeTo;

    @Column(name = "panel_count", nullable = false)
    private int panelCount;

    @Column(name = "pass_count", nullable = false)
    private int passCount;

    @Column(name = "fail_count", nullable = false)
    private int failCount;

    @Column(name = "manual_review_count", nullable = false)
    private int manualReviewCount;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
}
