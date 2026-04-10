package com.liamdn.grafanareporter.persistence;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "report_content")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReportContentEntity {

    @Id
    @Column(name = "report_id", length = 36)
    private String reportId;

    @Lob
    @Column(name = "html_content", nullable = false)
    private String htmlContent;
}
