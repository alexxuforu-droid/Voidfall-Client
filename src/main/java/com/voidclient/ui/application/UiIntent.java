package com.voidclient.ui.application;

/** Inputs understood by the UI state reducer. Minecraft input translation lives at the screen edge. */
public sealed interface UiIntent permits UiIntent.FocusNext, UiIntent.FocusPrevious,
    UiIntent.SetFocus, UiIntent.OpenConsole, UiIntent.CloseConsole, UiIntent.SetQuery {

    record FocusNext(int itemCount) implements UiIntent {}
    record FocusPrevious(int itemCount) implements UiIntent {}
    record SetFocus(int index, int itemCount) implements UiIntent {}
    record OpenConsole() implements UiIntent {}
    record CloseConsole() implements UiIntent {}
    record SetQuery(String value) implements UiIntent {}
}
