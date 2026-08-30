package com.voidclient.ai;

/**
 * Action vocabulary returned by the LLM. The orchestrator parses the LLM's
 * JSON response into one of these actions. Unknown actions fall through to
 * NO_OP.
 */
public enum AiAction {
    BUILD_STRUCTURE,
    GATHER_RESOURCE,
    PATHFIND_TO,
    ENGAGE_TARGET,
    GUARD_AREA,
    ASK_CLARIFY,
    NO_OP
}