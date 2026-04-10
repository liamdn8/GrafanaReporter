package com.liamdn.grafanareporter.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Panel {
    private int id;
    private String title;
    private String type;
    private String description;
    private boolean supported;
}
