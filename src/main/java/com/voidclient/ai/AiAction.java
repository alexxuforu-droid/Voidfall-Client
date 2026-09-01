package com.voidclient.ai;

/**
 * Action vocabulary returned by the LLM. The orchestrator parses the LLM's
 * JSON response into one of these actions. Unknown actions fall through to
 * NO_OP.
 *
 * Actions fall into categories:
 *  - Movement: PATHFIND_TO, FOLLOW_PLAYER
 *  - Building: BUILD_STRUCTURE, PLACE_BLOCK
 *  - Resource gathering: GATHER_RESOURCE, MINE_BLOCK, MINE_TREE, COLLECT_DROPS
 *  - Crafting & survival: CRAFT, EAT, SLEEP, EQUIP_ARMOR
 *  - Combat: ENGAGE_TARGET, GUARD_AREA
 *  - World: FISH, BREED_ANIMALS
 *  - Meta: PLAN (sub-task chain), ASK_CLARIFY, NO_OP
 */
public enum AiAction {
    // Movement
    PATHFIND_TO,
    FOLLOW_PLAYER,
    // Building
    BUILD_STRUCTURE,
    PLACE_BLOCK,
    // Resource gathering
    GATHER_RESOURCE,
    MINE_BLOCK,
    MINE_TREE,
    COLLECT_DROPS,
    // Crafting & survival
    CRAFT,
    EAT,
    SLEEP,
    EQUIP_ARMOR,
    // Combat
    ENGAGE_TARGET,
    GUARD_AREA,
    // World interaction
    FISH,
    BREED_ANIMALS,
    // Simulation (BLACK_MILK 8 ORACLE)
    PREDICT,
    // Meta
    PLAN,
    ASK_CLARIFY,
    NO_OP
}