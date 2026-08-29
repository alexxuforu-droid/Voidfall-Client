package com.voidclient.ui.application;

/**
 * Small deterministic reducer for shared UI state.
 *
 * It deliberately contains no Minecraft dependencies. That gives every
 * screen the same focus/query semantics and makes keyboard behavior testable.
 */
public final class UiStateStore {
    private UiState state = UiState.initial();

    public UiState state() {
        return state;
    }

    public UiState dispatch(UiIntent intent) {
        if (intent == null) {
            throw new IllegalArgumentException("intent cannot be null");
        }
        state = reduce(state, intent);
        return state;
    }

    static UiState reduce(UiState current, UiIntent intent) {
        return switch (intent) {
            case UiIntent.FocusNext next -> current.withFocus(step(current.focusIndex(), next.itemCount(), 1, next.itemCount()));
            case UiIntent.FocusPrevious previous -> current.withFocus(step(current.focusIndex(), previous.itemCount(), -1, previous.itemCount()));
            case UiIntent.SetFocus set -> current.withFocus(normalize(set.index(), set.itemCount()));
            case UiIntent.OpenConsole ignored -> current.withConsoleOpen(true);
            case UiIntent.CloseConsole ignored -> current.withConsoleOpen(false);
            case UiIntent.SetQuery query -> current.withQuery(normalizeQuery(query.value()));
        };
    }

    private static String normalizeQuery(String value) {
        return value == null ? "" : value.trim();
    }

    private static int step(int current, int itemCount, int delta, int count) {
        if (count <= 0) {
            return -1;
        }
        return normalize((current < 0 ? (delta > 0 ? -1 : 0) : current) + delta, itemCount);
    }

    private static int normalize(int index, int itemCount) {
        if (itemCount <= 0) {
            return -1;
        }
        return Math.floorMod(index, itemCount);
    }

    public record UiState(int focusIndex, boolean consoleOpen, String query, long revision) {
        public UiState {
            query = query == null ? "" : query;
            if (revision < 0) {
                throw new IllegalArgumentException("revision cannot be negative");
            }
        }

        public static UiState initial() {
            return new UiState(-1, false, "", 0);
        }

        private UiState withFocus(int value) {
            return new UiState(value, consoleOpen, query, revision + 1);
        }

        private UiState withConsoleOpen(boolean value) {
            return new UiState(focusIndex, value, query, revision + 1);
        }

        private UiState withQuery(String value) {
            return new UiState(focusIndex, consoleOpen, value, revision + 1);
        }
    }
}
