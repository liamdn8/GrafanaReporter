package com.liamdn.grafanareporter.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ConnectionStatusResponse {
    private String name;
    private String url;
    private boolean healthy;
    private String errorMessage;
}
