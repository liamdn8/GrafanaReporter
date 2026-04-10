package com.liamdn.grafanareporter.model;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DashboardSummary {
    private String uid;
    private String title;
    private String folderName;
    private List<String> tags;
}
