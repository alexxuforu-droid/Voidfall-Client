package com.voidclient.ui.application;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UiStateStoreTest {
    @Test
    void focusCyclesAndWrapsWithoutMinecraft() {
        UiStateStore store = new UiStateStore();

        assertEquals(-1, store.state().focusIndex());
        assertEquals(0, store.dispatch(new UiIntent.FocusNext(3)).focusIndex());
        assertEquals(1, store.dispatch(new UiIntent.FocusNext(3)).focusIndex());
        assertEquals(0, store.dispatch(new UiIntent.FocusPrevious(3)).focusIndex());
        assertEquals(2, store.dispatch(new UiIntent.FocusPrevious(3)).focusIndex());
    }

    @Test
    void emptyFocusSetRemainsUnfocused() {
        UiStateStore store = new UiStateStore();
        assertEquals(-1, store.dispatch(new UiIntent.SetFocus(4, 0)).focusIndex());
        assertEquals(-1, store.dispatch(new UiIntent.FocusNext(0)).focusIndex());
    }

    @Test
    void consoleAndQueryChangesAreMonotonic() {
        UiStateStore store = new UiStateStore();
        long revision = store.state().revision();

        assertTrue(store.dispatch(new UiIntent.OpenConsole()).consoleOpen());
        assertEquals("modules", store.dispatch(new UiIntent.SetQuery("modules")).query());
        assertFalse(store.dispatch(new UiIntent.CloseConsole()).consoleOpen());
        assertTrue(store.state().revision() > revision);
    }
}
