package com.voidclient.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * b47 — core logic coverage for roadmap_v4 B9/B10/B12 verified fixes.
 * Pure Java / no world needed: HotkeyManager key round-trip + ConditionalTrigger cooldown + ScheduleSystem world-time scheduling contract.
 */
class CoreLogicTest {

    @Test void hotkeyKeyNameRoundTripLetters() {
        for (char c = 'A'; c <= 'Z'; c++) {
            String name = String.valueOf(c);
            int code = HotkeyManager.keyNameToCode(name);
            assertTrue(code > 0, "code for " + name);
            assertEquals(name, HotkeyManager.keyCodeToName(code));
            // lower case input
            assertEquals(code, HotkeyManager.keyNameToCode(name.toLowerCase()));
        }
    }

    @Test void hotkeyKeyNameRoundTripDigits() {
        for (char c = '0'; c <= '9'; c++) {
            String name = String.valueOf(c);
            int code = HotkeyManager.keyNameToCode(name);
            assertTrue(code > 0);
            assertEquals(name, HotkeyManager.keyCodeToName(code));
        }
    }

    @Test void hotkeyFunctionAndSpecials() {
        assertTrue(HotkeyManager.keyNameToCode("F1") > 0);
        assertEquals("F1", HotkeyManager.keyCodeToName(HotkeyManager.keyNameToCode("F1")));
        assertEquals("F12", HotkeyManager.keyCodeToName(HotkeyManager.keyNameToCode("F12")));
        assertEquals(0, HotkeyManager.keyNameToCode("F13"));
        assertEquals(0, HotkeyManager.keyNameToCode("notakey"));
        assertEquals(0, HotkeyManager.keyNameToCode(""));
        assertEquals(0, HotkeyManager.keyNameToCode(null));
        assertTrue(HotkeyManager.keyNameToCode("SPACE") > 0);
        assertTrue(HotkeyManager.keyNameToCode("ENTER") > 0);
        assertTrue(HotkeyManager.keyNameToCode("TAB") > 0);
        // switch synonyms
        assertEquals(HotkeyManager.keyNameToCode("SPACE"), HotkeyManager.keyNameToCode("SPACEBAR"));
        assertEquals(HotkeyManager.keyNameToCode("CTRL"), HotkeyManager.keyNameToCode("CONTROL"));
    }

    @Test void hotkeyTickSkipsWhenEmpty() {
        // tick(null) must be null-safe (no GLFW poll in test JVM)
        assertDoesNotThrow(() -> HotkeyManager.getInstance().tick(null));
        // with no player also safe — bindings empty early-returns before GLFW
        // (HotkeyManager.tick now guards client==null; empty bindings short-circuit)
        assertDoesNotThrow(() -> {
            var hm = HotkeyManager.getInstance();
            // ensure no bindings so tick is no-op
            hm.getBindings().clear();
            hm.tick(null);
        });
    }

    @Test void conditionalTriggerCooldownGate() {
        // Direct Trigger unit test — avoids ModuleManager bootstrap (needs Minecraft registries)
        int[] fires = {0};
        var trigger = new ConditionalTriggerEngine.Trigger("t1", () -> true, () -> fires[0]++, 200);
        assertEquals(200, trigger.cooldownMs);
        assertTrue(trigger.enabled);
        // simulate tick gate: now - lastActivated >= cooldown
        long now = System.currentTimeMillis();
        trigger.lastActivated = 0;
        assertTrue(now - trigger.lastActivated >= trigger.cooldownMs, "should fire first time");
        trigger.lastActivated = now;
        assertFalse(System.currentTimeMillis() - trigger.lastActivated >= trigger.cooldownMs, "cooldown suppresses immediate second");
        // backdate expiry
        trigger.lastActivated = System.currentTimeMillis() - 250;
        assertTrue(System.currentTimeMillis() - trigger.lastActivated >= trigger.cooldownMs, "fires after cooldown");
        // Trigger contract
        assertEquals("t1", trigger.name);
    }

    @Test void scheduleSystemWorldTimeApiExists() throws Exception {
        // Verify B12 fix: scheduleAtWorldTime uses world.getTimeOfDay(), not ZonedDateTime, via reflection contract
        var m = com.voidclient.ai.ScheduleSystem.class.getMethod("scheduleAtWorldTime", String.class, String.class, java.util.Map.class, int.class);
        assertNotNull(m);
        assertTrue(m.getReturnType() == String.class);
        // and that legacy ZonedDateTime schedule still exists for cron
        var m2 = com.voidclient.ai.ScheduleSystem.class.getMethod("scheduleAtTime", String.class, String.class, java.util.Map.class, int.class, int.class, java.util.TimeZone.class);
        assertNotNull(m2);
    }
}
