package com.voidclient.integration;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IntegrationManagerTest {

    @Test
    void structuredLogIsValidJsonWithStableFields() {
        String line = IntegrationManager.formatStructuredLog(123L, "Kill Aura", "attack", "target=Zombie");
        JsonObject json = JsonParser.parseString(line).getAsJsonObject();

        assertEquals(123L, json.get("time").getAsLong());
        assertEquals("Kill Aura", json.get("module").getAsString());
        assertEquals("attack", json.get("action").getAsString());
        assertEquals("target=Zombie", json.get("detail").getAsString());
    }

    @Test
    void structuredLogEscapesUntrustedText() {
        String line = IntegrationManager.formatStructuredLog(1L, "module\"", "action\n", "detail\\value");

        assertTrue(line.startsWith("{"));
        assertTrue(JsonParser.parseString(line).isJsonObject());
    }
}
