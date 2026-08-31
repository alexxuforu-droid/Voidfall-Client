package com.voidclient.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.brigadier.tree.RootCommandNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * GLASS_MARROW Vein 7 (WELD) — walks a Brigadier dispatcher and renders
 * the command tree.
 *
 * <p>Help output was previously a hand-maintained list in
 * {@code VoidCommand.showHelp()} that drifted from the real registrations
 * (missing `ai`, `browser`, `tour`, `help`, … while listing commands that
 * no longer exist). The docs generator in Wave 6 duplicated the same list
 * a third time. This introspector is the single source: help text and
 * docs render from the dispatcher that actually answers the commands.</p>
 */
public final class CommandIntrospector {

    private CommandIntrospector() {}

    /** One row of the rendered tree: the full usage path + optional hint. */
    public record CommandRow(String path, String hint) {}

    /**
     * Flatten a dispatcher into usage rows, depth-first, literals sorted
     * alphabetically at each level. The root's first literal (the
     * namespace, e.g. "voidfall") is preserved in every path.
     */
    public static List<CommandRow> inspect(CommandDispatcher<?> dispatcher) {
        List<CommandRow> out = new ArrayList<>();
        if (dispatcher == null) return out;
        walk(dispatcher.getRoot(), "", out, true);
        return out;
    }

    private static void walk(CommandNode<?> node, String prefix, List<CommandRow> out, boolean isRoot) {
        List<CommandNode<?>> children = new ArrayList<>(node.getChildren());
        children.sort(Comparator.comparing(c -> c.getName()));

        for (CommandNode<?> child : children) {
            String path = prefix.isEmpty() ? child.getName() : prefix + " " + child.getName();
            boolean isNamespace = isRoot;
            if (child instanceof LiteralCommandNode<?> lit) {
                if (lit.getCommand() != null && !isNamespace) {
                    // A runnable node: emit one row, plus its argument children.
                    String hint = lit.getUsageText() != null && !lit.getUsageText().isEmpty()
                        ? lit.getUsageText() : "";
                    out.add(new CommandRow(path, hint));
                } else if (isNamespace) {
                    // The first literal (e.g. "voidfall") — just descend.
                    out.add(new CommandRow(path, ""));
                }
            }
            walk(child, isNamespace ? path : path, out, false);
        }
    }

    /**
     * Render the tree as chat-ready lines: "/voidfall stop [confirm] — …".
     * Arguments appear as Brigadier usage text where present.
     */
    public static List<String> renderChatLines(CommandDispatcher<?> dispatcher) {
        List<String> out = new ArrayList<>();
        for (CommandRow row : inspect(dispatcher)) {
            String line = "/" + row.path() + (row.hint().isEmpty() ? "" : " " + row.hint());
            out.add(line);
        }
        return out;
    }

    /**
     * Render the tree as Markdown rows for the docs generator
     * (docs/commands.md can be regenerated from this).
     */
    public static String renderMarkdown(CommandDispatcher<?> dispatcher) {
        StringBuilder sb = new StringBuilder();
        sb.append("| Command | Usage |\n|---|---|\n");
        for (CommandRow row : inspect(dispatcher)) {
            sb.append("| `").append(row.path()).append("` | ")
              .append(row.hint().isEmpty() ? "—" : row.hint())
              .append(" |\n");
        }
        return sb.toString();
    }
}