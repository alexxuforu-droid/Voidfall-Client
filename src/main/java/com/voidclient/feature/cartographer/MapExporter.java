package com.voidclient.feature.cartographer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Map;

/**
 * BLACK_MILK Feature 7 (CARTOGRAPHER) — PNG export.
 *
 * <p>»Exportable as PNG (per-chunk color sampler).« One pixel per
 * sampled chunk; the crop bounds are the explored bounding box. Colors
 * are the Cartographer palette (biome base + elevation tint). No data
 * leaves the client — the file lands next to the game dir.</p>
 */
public final class MapExporter {

    private MapExporter() {}

    /**
     * Export the sampled map to {@code destFile} (png).
     * Returns pixels written, or -1 on failure.
     */
    public static int exportPng(Map<String, Cartographer.ChunkSample> samples, File destFile) {
        try {
            if (samples.isEmpty()) return -1;
            // Bounds
            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
            int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
            for (String k : samples.keySet()) {
                String[] f = k.split(",");
                int cx = Integer.parseInt(f[0]);
                int cz = Integer.parseInt(f[1]);
                minX = Math.min(minX, cx); maxX = Math.max(maxX, cx);
                minZ = Math.min(minZ, cz); maxZ = Math.max(maxZ, cz);
            }
            int w = maxX - minX + 1;
            int h = maxZ - minZ + 1;

            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (var e : samples.entrySet()) {
                String[] f = e.getKey().split(",");
                int px = Integer.parseInt(f[0]) - minX;
                int py = Integer.parseInt(f[1]) - minZ;
                int argb = Cartographer.chunkColor(e.getValue());
                img.setRGB(px, py, argb & 0xFFFFFF); // TYPE_INT_RGB: strip alpha
            }
            // Player marker = the center chunk of the crop is NOT assumed;
            // the caller passes the player's chunk via a marker if desired.
            ImageIO.write(img, "png", destFile);
            return w * h;
        } catch (Exception e) {
            return -1;
        }
    }
}