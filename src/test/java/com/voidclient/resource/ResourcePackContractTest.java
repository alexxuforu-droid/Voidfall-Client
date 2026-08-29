package com.voidclient.resource;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Source-level guard for the shipped v4 visual contract. */
class ResourcePackContractTest {
    private static final Path PACK = Path.of("voidfall-theme-pack");

    @Test
    void packMetadataTargetsMinecraft1211() throws Exception {
        String metadata = Files.readString(PACK.resolve("pack.mcmeta"));

        assertTrue(metadata.contains("\"pack_format\": 34"), "pack must target MC 1.21.1");
        assertTrue(metadata.toLowerCase().contains("ivory"), "pack description should describe the v4 identity");
        assertTrue(Files.exists(PACK.resolve("pack.png")));
    }

    @Test
    void requiredVoidfallSurfacesAreGenerated() {
        assertAll(
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/gui/sprites/widget/button.png"))),
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/gui/sprites/widget/button_highlighted.png"))),
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/gui/title/background/panorama_0.png"))),
            () -> assertTrue(Files.exists(PACK.resolve("assets/minecraft/textures/item/blaze_rod.png")))
        );
    }
}
