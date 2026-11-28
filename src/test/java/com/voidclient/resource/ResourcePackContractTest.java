package com.voidclient.resource;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Source-level guard for the shipped pack contract.
 *
 * <p>P4.3 (THE VOID): the pack is v5.0.0 — the white-diamond identity.
 * This contract also pins launcher parity (ONE FACE): the mod's
 * VoidRender accent, the launcher's --accent, and the pack's ACCENT
 * are one value — pure white. Any surface drifting off the shared
 * identity fails here.</p>
 */
class ResourcePackContractTest {
    private static final Path PACK = Path.of("voidfall-theme-pack");

    @Test
    void packMetadataTargetsMinecraft1211() throws Exception {
        String metadata = Files.readString(PACK.resolve("pack.mcmeta"));

        assertTrue(metadata.contains("\"pack_format\": 34"), "pack must target MC 1.21.1");
        // P4.3: the v5 identity — The Void (white on black), not v4 ivory.
        assertTrue(metadata.toLowerCase().contains("the void"),
            "pack description should describe the v5 identity (The Void)");
        assertTrue(Files.exists(PACK.resolve("pack.png")));
    }

    @Test
    void packVersionIsStamps500() throws Exception {
        String v = Files.readString(PACK.resolve("voidfall.version")).trim();
        assertTrue(v.startsWith("5.1.0"),
            "P7: pack version is the one 5.1.0 stamp (got " + v + ")");
        String rootVersion = Files.readString(Path.of("pack.version"));
        assertTrue(rootVersion.contains("\"version\": \"5.1.0\""),
            "pack.version source-of-truth is 5.1.0");
    }

    @Test
    void requiredVoidfallSurfacesAreGenerated() {
        assertAll(
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/gui/sprites/widget/button.png"))),
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/gui/sprites/widget/button_highlighted.png"))),
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/gui/title/background/panorama_0.png"))),
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/item/blaze_rod.png"))),
            // P4.4 coverage extension — the new chrome surfaces.
            // 5.1.0: chat.png override REMOVED (it fought vanilla's real
            // chat renderer); the vanilla-exact container surfaces from
            // repack_vanilla_gui.py are the contract now.
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/gui/container/inventory.png")),
                "P4.4+5.1.0: inventory themed (vanilla-exact recolor)"),
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/gui/container/horse.png")),
                "P4.4+5.1.0: horse GUI themed (vanilla-exact recolor)"),
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/gui/container/generic_54.png")),
                "P4.4+5.1.0: chest themed (vanilla-exact recolor)"),
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/gui/advancements/toast.png")),
                "P4.4: advancement toast frame themed"),
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/gui/bossbar.png")),
                "P4.4: boss bar themed")
        );
    }

    /**
     * P4.3 (ONE FACE): launcher parity — the mod accent, the launcher
     * accent, and the pack accent must all be pure white. One spec,
     * three renderers.
     */
    @Test
    void oneFaceWhiteAccentAcrossAllThreeSurfaces() throws Exception {
        // 1. Mod: VoidRender.ACCENT
        String mod = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/render/VoidRender.java"));
        assertTrue(mod.contains("int ACCENT      = 0xFFFFFFFF"),
            "mod accent is pure white (got drifted VoidRender)");

        // 2. Launcher: --accent
        String css = Files.readString(Path.of("launcher/ui/app.css"));
        assertTrue(css.contains("--accent: #ffffff"),
            "launcher accent is pure white");

        // 3. Pack: gen_pack_assets ACCENT token
        String forge = Files.readString(Path.of("scripts/gen_pack_assets.py"));
        assertTrue(forge.contains("ACCENT    = (0xFF,0xFF,0xFF,255)"),
            "pack forge accent is pure white");
    }

    /**
     * P4.3: no teal residue — the old brand cyan is banned from every
     * surface's active tokens.
     */
    @Test
    void noTealResidueInTheActiveTokens() throws Exception {
        List<String> surfaces = List.of(
            "src/main/java/com/voidclient/ui/render/VoidRender.java",
            "scripts/gen_pack_assets.py",
            "launcher/ui/app.css");
        for (String surface : surfaces) {
            String src = Files.readString(Path.of(surface));
            // The v2 hexes are gone from ACTIVE token lines (the launcher
            // css and forge may keep them in comments/history only).
            assertFalse(src.contains("ACCENT    = (0x63,0xD8,0xD2,255)"),
                surface + " still defines the teal accent");
            assertFalse(src.contains("--accent: #63d8d2"),
                surface + " still defines the teal accent");
            assertFalse(src.contains("int ACCENT      = 0xFF63D8D2"),
                surface + " still defines the teal accent");
        }
    }
}
