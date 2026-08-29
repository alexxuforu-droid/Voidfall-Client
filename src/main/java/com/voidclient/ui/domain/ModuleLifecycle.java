package com.voidclient.ui.domain;

/** UI-safe lifecycle vocabulary. Runtime modules may have richer internal states. */
public enum ModuleLifecycle {
    DISABLED,
    RUNNING,
    PAUSED,
    BLOCKED,
    ERROR;

    public static ModuleLifecycle from(boolean enabled, boolean paused, boolean blocked) {
        if (blocked) return BLOCKED;
        if (!enabled) return DISABLED;
        return paused ? PAUSED : RUNNING;
    }
}
