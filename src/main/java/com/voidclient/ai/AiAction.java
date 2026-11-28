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
    // Detailing (ARTISAN 3 ORNAMENT)
    DETAIL_BUILD,
    // Redstone intelligence (ARTISAN 4 CIRCUIT)
    INSPECT_CIRCUIT,
    BUILD_CIRCUIT,
    // Generic player verbs (ARTISAN 1 HANDS)
    ATTACK,
    USE_ITEM,
    INTERACT,
    PLACE,
    DROP,
    SELECT_SLOT,
    LOOK,
    JUMP,
    // P2.1 (ONE BRAIN): SNEAK/SPRINT — PlayerActionExecutor's dead
    // setSneaking/setSprinting methods become live verbs; the CHANGELOG
    // 4.6.0 claim finally becomes true.
    SNEAK,
    SPRINT,
    INSPECT_AREA,
    // Meta
    PLAN,
    ASK_CLARIFY,
    NO_OP
}