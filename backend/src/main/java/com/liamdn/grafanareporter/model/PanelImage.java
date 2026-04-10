package com.liamdn.grafanareporter.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PanelImage {
    private int panelId;
    private boolean available;
    private byte[] pngBytes;
    private String errorMessage;

    /**
     * Creates a placeholder PanelImage for cases where image capture failed.
     * Returns a PanelImage with available=false and a 1x1 transparent PNG.
     */
    public static PanelImage placeholder(int panelId, String errorMessage) {
        // Minimal valid 1x1 transparent PNG (67 bytes)
        byte[] transparentPng = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4,
            (byte) 0x89, 0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41,
            0x54, 0x78, (byte) 0x9C, 0x62, 0x00, 0x00, 0x00, 0x02,
            0x00, 0x01, (byte) 0xE5, 0x27, (byte) 0xDE, (byte) 0xFC, 0x00, 0x00,
            0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, (byte) 0xAE, 0x42,
            0x60, (byte) 0x82
        };
        return new PanelImage(panelId, false, transparentPng, errorMessage);
    }
}
