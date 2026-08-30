package com.voidclient.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AiCommandTest {

    @Test
    void parsesBuildStructureAction() {
        String json = "{\"action\":\"BUILD_STRUCTURE\",\"structure\":\"castle\",\"position\":\"here\"}";
        AiCommand cmd = AiCommand.fromJson(json);
        assertNotNull(cmd);
        assertEquals(AiAction.BUILD_STRUCTURE, cmd.action);
        assertEquals("castle", cmd.structure);
        assertEquals("here", cmd.position);
        assertTrue(cmd.isValid());
    }

    @Test
    void parsesGatherResourceWithAmount() {
        String json = "{\"action\":\"GATHER_RESOURCE\",\"resource\":\"wood\",\"amount\":64}";
        AiCommand cmd = AiCommand.fromJson(json);
        assertNotNull(cmd);
        assertEquals(AiAction.GATHER_RESOURCE, cmd.action);
        assertEquals("wood", cmd.resource);
        assertEquals(64, cmd.amount);
        assertTrue(cmd.isValid());
    }

    @Test
    void parsesPathfindToCoords() {
        String json = "{\"action\":\"PATHFIND_TO\",\"target\":\"100 64 -200\"}";
        AiCommand cmd = AiCommand.fromJson(json);
        assertNotNull(cmd);
        assertEquals(AiAction.PATHFIND_TO, cmd.action);
        assertEquals("100 64 -200", cmd.target);
        assertTrue(cmd.isValid());
    }

    @Test
    void parsesEngageTargetByName() {
        String json = "{\"action\":\"ENGAGE_TARGET\",\"target\":\"Steve\"}";
        AiCommand cmd = AiCommand.fromJson(json);
        assertNotNull(cmd);
        assertEquals(AiAction.ENGAGE_TARGET, cmd.action);
        assertEquals("Steve", cmd.target);
        assertTrue(cmd.isValid());
    }

    @Test
    void parsesGuardAreaWithRadius() {
        String json = "{\"action\":\"GUARD_AREA\",\"radius\":16}";
        AiCommand cmd = AiCommand.fromJson(json);
        assertNotNull(cmd);
        assertEquals(AiAction.GUARD_AREA, cmd.action);
        assertEquals(16, cmd.radius);
        assertTrue(cmd.isValid());
    }

    @Test
    void parsesAskClarify() {
        String json = "{\"action\":\"ASK_CLARIFY\",\"question\":\"What structure?\"}";
        AiCommand cmd = AiCommand.fromJson(json);
        assertNotNull(cmd);
        assertEquals(AiAction.ASK_CLARIFY, cmd.action);
        assertEquals("What structure?", cmd.question);
        assertTrue(cmd.isValid());
    }

    @Test
    void parsesNoOp() {
        String json = "{\"action\":\"NO_OP\",\"reason\":\"unsafe request\"}";
        AiCommand cmd = AiCommand.fromJson(json);
        assertNotNull(cmd);
        assertEquals(AiAction.NO_OP, cmd.action);
        assertEquals("unsafe request", cmd.reason);
        assertTrue(cmd.isValid());  // NO_OP is always valid
    }

    @Test
    void unknownActionMapsToNoOp() {
        String json = "{\"action\":\"LAUNCH_NUKE\"}";
        AiCommand cmd = AiCommand.fromJson(json);
        assertNotNull(cmd);
        assertEquals(AiAction.NO_OP, cmd.action);
        assertTrue(cmd.reason.contains("LAUNCH_NUKE"));
    }

    @Test
    void malformedJsonReturnsNull() {
        assertNull(AiCommand.fromJson(null));
        assertNull(AiCommand.fromJson(""));
        assertNull(AiCommand.fromJson("not json"));
        assertNull(AiCommand.fromJson("{}"));  // missing action
        assertNull(AiCommand.fromJson("{\"action\":null}"));
    }

    @Test
    void buildStructureWithoutStructureIsInvalid() {
        String json = "{\"action\":\"BUILD_STRUCTURE\"}";
        AiCommand cmd = AiCommand.fromJson(json);
        assertNotNull(cmd);
        assertFalse(cmd.isValid());
    }

    @Test
    void caseInsensitiveActionName() {
        String json = "{\"action\":\"build_structure\",\"structure\":\"wall\"}";
        AiCommand cmd = AiCommand.fromJson(json);
        assertNotNull(cmd);
        assertEquals(AiAction.BUILD_STRUCTURE, cmd.action);
        assertTrue(cmd.isValid());
    }

    @Test
    void parsesPlanWithSubActions() {
        String json = "{\"action\":\"PLAN\",\"steps\":["
            + "{\"action\":\"MINE_TREE\",\"mtreeCount\":2},"
            + "{\"action\":\"CRAFT\",\"craftItem\":\"oak_planks\",\"craftCount\":64},"
            + "{\"action\":\"BUILD_STRUCTURE\",\"structure\":\"small_house\"}"
            + "]}";
        AiCommand cmd = AiCommand.fromJson(json);
        assertNotNull(cmd);
        assertEquals(AiAction.PLAN, cmd.action);
        assertNotNull(cmd.subActions);
        assertEquals(3, cmd.subActions.size());
        assertEquals(AiAction.MINE_TREE,    cmd.subActions.get(0).action);
        assertEquals(AiAction.CRAFT,        cmd.subActions.get(1).action);
        assertEquals(AiAction.BUILD_STRUCTURE, cmd.subActions.get(2).action);
        assertTrue(cmd.isValid());
    }

    @Test
    void planWithoutStepsIsInvalid() {
        AiCommand cmd = AiCommand.fromJson("{\"action\":\"PLAN\"}");
        assertNotNull(cmd);
        assertFalse(cmd.isValid());
    }

    @Test
    void parsesMineTree() {
        AiCommand cmd = AiCommand.fromJson(
            "{\"action\":\"MINE_TREE\",\"mtreeCount\":3,\"mtreeRadius\":48}");
        assertNotNull(cmd);
        assertEquals(AiAction.MINE_TREE, cmd.action);
        assertEquals(3, cmd.mtreeCount);
        assertEquals(48, cmd.mtreeRadius);
        assertTrue(cmd.isValid());
    }

    @Test
    void parsesCraft() {
        AiCommand cmd = AiCommand.fromJson(
            "{\"action\":\"CRAFT\",\"craftItem\":\"oak_planks\",\"craftCount\":64}");
        assertNotNull(cmd);
        assertEquals(AiAction.CRAFT, cmd.action);
        assertEquals("oak_planks", cmd.craftItem);
        assertEquals(64, cmd.craftCount);
        assertTrue(cmd.isValid());
    }

    @Test
    void booleanActionsAreAlwaysValid() {
        for (String a : new String[]{"EAT", "SLEEP", "EQUIP_ARMOR", "COLLECT_DROPS",
                                       "FISH", "BREED_ANIMALS", "MINE_TREE"}) {
            AiCommand cmd = AiCommand.fromJson("{\"action\":\"" + a + "\"}");
            assertNotNull(cmd, a + " should parse");
            assertTrue(cmd.isValid(), a + " should be valid");
        }
    }
}