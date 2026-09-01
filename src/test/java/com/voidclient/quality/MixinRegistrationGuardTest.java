package com.voidclient.quality;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SILK_LACQUER Wave 0 (TRUTH) — the mixin-registration guard.
 *
 * <p>The audit found {@code MouseMixin} and {@code KeyboardMixin}
 * written, defensive, and completely inert: they were never added to
 * {@code voidclient.mixins.json}, so the browser could not be clicked
 * and every toast's dismiss/copy buttons were dead. The feature
 * looked shipped; the injector never fired.</p>
 *
 * <p>This guard makes that class of bug unshippable: every
 * {@code *Mixin.java} / {@code *Accessor.java} under the mixin package
 * MUST be registered in the json (client OR server list) or appear in
 * the {@link #INTENTIONALLY_UNREGISTERED} whitelist below with a
 * reason. New file + forgotten json = red build.</p>
 */
class MixinRegistrationGuardTest {

    /**
     * Mixins that deliberately ship unregistered. Every entry needs a
     * reason; every reason gets checked when this list is touched.
     */
    private static final Set<String> INTENTIONALLY_UNREGISTERED = Set.of(
        // "GameMenuInterceptMixin" — superseded by GameMenuScreenMixin
        // (the pause-menu button). Pending deletion in Wave 2; NOT to
        // be registered.
        "GameMenuInterceptMixin",
        // "MinecraftClientMixin" — no consumer found in the audit;
        // pending Wave 2 inspection/deletion; NOT to be registered.
        "MinecraftClientMixin"
    );

    @Test
    void everyMixinFileIsRegisteredOrWhitelisted() throws IOException {
        List<String> inPackage = new ArrayList<>();
        try (Stream<Path> s = Files.list(Path.of(
                "src/main/java/com/voidclient/mixin"))) {
            s.map(p -> p.getFileName().toString())
             .filter(n -> n.endsWith(".java"))
             .map(n -> n.substring(0, n.length() - 5)) // strip .java
             .filter(n -> n.endsWith("Mixin") || n.endsWith("Accessor"))
             .forEach(inPackage::add);
        }
        assertFalse(inPackage.isEmpty(), "sanity: the mixin package is populated");

        Set<String> registered = registeredNames();
        List<String> unregistered = new ArrayList<>();
        for (String name : inPackage) {
            if (registered.contains(name)) continue;
            if (INTENTIONALLY_UNREGISTERED.contains(name)) continue;
            unregistered.add(name);
        }
        assertTrue(unregistered.isEmpty(),
            "mixin files exist but are NOT registered in voidclient.mixins.json "
            + "(they are completely inert at runtime — this is exactly how "
            + "MouseMixin/KeyboardMixin shipped broken): "
            + unregistered
            + (unregistered.isEmpty() ? "" : " — register them or whitelist "
                + "with a reason in MixinRegistrationGuardTest"));
    }

    @Test
    void theP0InputMixinsAreRegistered() throws IOException {
        // The specific audit findings — pinned forever so they can never
        // silently drop out again (a json edit could re-break them).
        Set<String> registered = registeredNames();
        assertTrue(registered.contains("MouseMixin"),
            "MouseMixin feeds the browser clicks + every toast's "
            + "dismiss/copy buttons — must stay registered");
        assertTrue(registered.contains("KeyboardMixin"),
            "KeyboardMixin feeds browser keyboard input — must stay registered");
        assertTrue(registered.contains("EntityTrackerMixin"),
            "EntityTrackerMixin feeds the bestiary — must stay registered");
    }

    @Test
    void whitelistEntriesActuallyExist() throws IOException {
        // A whitelist entry whose file was deleted would silently rot.
        List<String> inPackage = new ArrayList<>();
        try (Stream<Path> s = Files.list(Path.of(
                "src/main/java/com/voidclient/mixin"))) {
            s.map(p -> p.getFileName().toString())
             .filter(n -> n.endsWith(".java"))
             .map(n -> n.substring(0, n.length() - 5))
             .forEach(inPackage::add);
        }
        for (String whitelisted : INTENTIONALLY_UNREGISTERED) {
            assertTrue(inPackage.contains(whitelisted),
                "whitelisted-but-missing: " + whitelisted
                + " — remove it from INTENTIONALLY_UNREGISTERED");
        }
    }

    @Test
    void registeredNamesAllResolveToFiles() throws IOException {
        // And the inverse: json entries whose files were renamed/deleted
        // fail the mixin at BOOT with a hard crash (required=true).
        Set<String> registered = registeredNames();
        Set<String> files = new HashSet<>();
        try (Stream<Path> s = Files.list(Path.of(
                "src/main/java/com/voidclient/mixin"))) {
            s.map(p -> p.getFileName().toString())
             .filter(n -> n.endsWith(".java"))
             .map(n -> n.substring(0, n.length() - 5))
             .forEach(files::add);
        }
        for (String name : registered) {
            assertTrue(files.contains(name),
                "voidclient.mixins.json registers '" + name
                + "' but no such file exists — the game would crash at boot");
        }
    }

    private static Set<String> registeredNames() throws IOException {
        JsonObject json = new Gson().fromJson(
            Files.readString(Path.of("src/main/resources/voidclient.mixins.json")),
            JsonObject.class);
        Set<String> out = new HashSet<>();
        if (json.has("client")) json.getAsJsonArray("client")
            .forEach(e -> out.add(e.getAsString()));
        if (json.has("mixins")) json.getAsJsonArray("mixins")
            .forEach(e -> out.add(e.getAsString()));
        return out;
    }
}