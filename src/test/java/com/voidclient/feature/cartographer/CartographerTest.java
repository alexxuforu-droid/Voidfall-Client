package com.voidclient.feature.cartographer;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BLACK_MILK Feature 7 (CARTOGRAPHER) — the map contract. The palette
 * + exporter are pure logic: fully exercised. The sampling cap + wiring
 * are pinned structurally.
 */
class CartographerTest {

    @Test
    void biomePaletteIsDistinctAndStable() {
        // The legend must be readable: no two common biome groups share a color.
        int ocean = Cartographer.biomeColor("ocean");
        int desert = Cartographer.biomeColor("desert");
        int forest = Cartographer.biomeColor("forest");
        int snow = Cartographer.biomeColor("snowy_plains");
        int plains = Cartographer.biomeColor("plains");
        assertNotEquals(ocean, desert);
        assertNotEquals(ocean, forest);
        assertNotEquals(desert, snow);
        assertNotEquals(forest, plains);
        // Stable across nulls/unknowns.
        assertEquals(Cartographer.biomeColor(null), Cartographer.biomeColor("???"));
    }

    @Test
    void elevationTintBrightensHighAndDarkensLow() {
        int base = Cartographer.elevationTint(0xFF808080, 62); // sea level
        int high = Cartographer.elevationTint(0xFF808080, 120);
        int low = Cartographer.elevationTint(0xFF808080, 10);
        int baseLum = (base >> 16) & 0xFF;
        assertTrue(((high >> 16) & 0xFF) > baseLum, "mountains brighten");
        assertTrue(((low >> 16) & 0xFF) < baseLum, "caves darken");
        // Clamped at extremes — no channel wrap (0..255 stays 0..255).
        int extreme = Cartographer.elevationTint(0xFFFEFEFE, 320);
        assertEquals(255, (extreme >> 16) & 0xFF);
        int extremeLow = Cartographer.elevationTint(0xFF050505, -64);
        assertTrue((extremeLow >> 16) & 0xFF >= 0,
            "clamped low never wraps negative");
        assertTrue(((extremeLow >> 16) & 0xFF) <= 5, "already-dark stays dark");
    }

    @Test
    void pngExportRoundTrips() throws Exception {
        Map<String, Cartographer.ChunkSample> s = new HashMap<>();
        s.put("0,0", new Cartographer.ChunkSample("plains", 64));
        s.put("1,0", new Cartographer.ChunkSample("ocean", 58));
        s.put("0,1", new Cartographer.ChunkSample("desert", 70));
        s.put("2,2", new Cartographer.ChunkSample("forest", 80));

        File tmp = File.createTempFile("voidfall-map-test", ".png");
        tmp.deleteOnExit();
        int pixels = MapExporter.exportPng(s, tmp);
        assertEquals(9, pixels, "3x3 bounding box = 9 pixels");

        BufferedImage img = ImageIO.read(tmp);
        assertEquals(3, img.getWidth());
        assertEquals(3, img.getHeight());
        // The distinct biomes landed as distinct pixels.
        int p00 = img.getRGB(0, 0) & 0xFFFFFF;
        int p10 = img.getRGB(1, 0) & 0xFFFFFF;
        int p01 = img.getRGB(0, 1) & 0xFFFFFF;
        assertNotEquals(p00, p10);
        assertNotEquals(p00, p01);

        // Empty map -> -1, no file.
        File tmp2 = File.createTempFile("voidfall-map-empty", ".png");
        tmp2.deleteOnExit();
        assertEquals(-1, MapExporter.exportPng(new HashMap<>(), tmp2));
    }

    @Test
    void samplingCapAndWarnPinned() throws Exception {
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/cartographer/Cartographer.java"));
        assertTrue(src.contains("MAX_CHUNK_SAMPLES = 50_000"),
            "the plan's 50k-chunk cap");
        assertTrue(src.contains("WARN_THRESHOLD"), "the plan's above-cap warning");
        assertTrue(src.contains("isChunkLoaded"),
            "sampling must only inspect loaded chunks (no generation)");
    }

    @Test
    void tickAndCommandAreWired() throws Exception {
        String mod = Files.readString(Path.of(
            "src/main/java/com/voidclient/VoidClientMod.java"));
        assertTrue(mod.contains("Cartographer.tick(client)"),
            "the sampler runs from the client tick");
        String cmd = Files.readString(Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        assertTrue(cmd.contains("literal(\"map\")"), "/voidfall map exists");
        assertTrue(cmd.contains("literal(\"show\")") && cmd.contains("literal(\"export\")"),
            "show + export subcommands");
        assertTrue(cmd.contains("CartographerScreen()"), "show opens the screen");
        assertTrue(cmd.contains("exportPng"), "export routes to the PNG writer");
    }

    @Test
    void noDataLeavesTheClient() throws Exception {
        // The plan's hard constraint: local only.
        for (String f : new String[]{
                "src/main/java/com/voidclient/feature/cartographer/Cartographer.java",
                "src/main/java/com/voidclient/feature/cartographer/MapExporter.java"}) {
            String src = Files.readString(Path.of(f));
            assertFalse(src.contains("HttpClient"), f + " no network");
            assertFalse(src.contains("Socket"), f + " no sockets");
            assertFalse(src.contains("http"), f + " no URLs");
        }
    }
}