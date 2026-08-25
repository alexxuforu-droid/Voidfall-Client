package com.voidclient.ui.render;

import net.minecraft.client.gui.DrawContext;

/**
 * VoidGlyphs — vector-pixel icon set for Deep Void Terminal.
 * 8x8 logical grids rendered as crisp fills. ZERO emoji anywhere.
 * All glyphs share one palette-pass color; caller owns color/state.
 */
public final class VoidGlyphs {

    private VoidGlyphs() {}

    // ==== 8x8 pixel maps ('#' = filled) ====

    private static final String[] PX_MODULES = {
        "###.###.",
        "###.###.",
        "###.###.",
        "........",
        "........",
        "###.###.",
        "###.###.",
        "###.###."
    };

    private static final String[] PX_BUILD = { // hammer
        ".######.",
        ".######.",
        "...##...",
        "...##...",
        "...##...",
        "...##...",
        "...##...",
        "........"
    };

    private static final String[] PX_PRESETS = { // layers
        "...##...",
        "..####..",
        ".######.",
        "########",
        "........",
        ".######.",
        "########",
        "........"
    };

    private static final String[] PX_STATUS = { // pulse wave
        "........",
        "......#.",
        ".....##.",
        "#...##..",
        "##.##...",
        ".###....",
        "..#.....",
        "........"
    };

    private static final String[] PX_SETTINGS = { // sliders
        "........",
        "######..",
        "........",
        "..######",
        "........",
        ".######.",
        "........",
        "........"
    };

    private static final String[] PX_HELP = { // question mark
        ".######.",
        "##....##",
        "......##",
        "....###.",
        "...##...",
        "........",
        "...##...",
        "...##..."
    };

    private static final String[] PX_CROSSHAIR = {
        "...##...",
        "...##...",
        "........",
        "###..###",
        "###..###",
        "........",
        "...##...",
        "...##..."
    };

    private static final String[] PX_MINE = { // pickaxe
        ".######.",
        "##....##",
        "......##",
        "....##..",
        "...##...",
        "..##....",
        ".##.....",
        "##......"
    };

    private static final String[] PX_FARM = { // sprout
        "........",
        ".##..##.",
        "##.##.##",
        "...##...",
        "...##...",
        "..####..",
        ".######.",
        "........"
    };

    private static final String[] PX_STOP = { // filled square
        "........",
        ".######.",
        ".######.",
        ".######.",
        ".######.",
        ".######.",
        ".######.",
        "........"
    };

    private static final String[] PX_HEART = {
        ".##..##.",
        "########",
        "########",
        "########",
        ".######.",
        "..####..",
        "...##...",
        "........"
    };

    private static final String[] PX_HUNGER = { // drumstick
        "....###.",
        "...#####",
        "...#####",
        "..#####.",
        ".#.###..",
        "##..##..",
        "#.......",
        "........"
    };

    private static final String[] PX_SHIELD = {
        "########",
        "########",
        "########",
        ".######.",
        ".######.",
        "..####..",
        "...##...",
        "........"
    };

    private static final String[] PX_BOLT = {
        "....##..",
        "...##...",
        "..##....",
        ".#####..",
        "...##...",
        "..##....",
        ".##.....",
        "##......"
    };

    private static final String[] PX_CLOCK = {
        "..####..",
        ".##..##.",
        "##....#.",
        "##..#.#.",
        "##....#.",
        "##....##",
        ".##..##.",
        "..####.."
    };

    private static final String[] PX_DIAMOND = {
        "..####..",
        ".######.",
        "########",
        "########",
        ".######.",
        "..####..",
        "...##...",
        "........"
    };

    private static final String[] PX_CUBE = {
        ".######.",
        "##....##",
        "##....##",
        "##....##",
        "##....##",
        "##....##",
        ".######.",
        "........"
    };

    private static final String[] PX_ARROW_RIGHT = { // also PLAY
        "#.......",
        "##......",
        "###.....",
        "####....",
        "####....",
        "###.....",
        "##......",
        "#......."
    };

    private static final String[] PX_CHECK = {
        "........",
        ".......#",
        "......##",
        "##...##.",
        ".##.##..",
        "..###...",
        "...#....",
        "........"
    };

    private static final String[] PX_X_MARK = {
        "##....##",
        "###..###",
        ".######.",
        "..####..",
        "..####..",
        ".######.",
        "###..###",
        "##....##"
    };

    private static final String[] PX_WARNING = {
        "...##...",
        "...##...",
        "..####..",
        "..#.##..",
        ".##..##.",
        ".#....#.",
        "#......#",
        "########"
    };

    private static final String[] PX_PAUSE = {
        "##...##.",
        "##...##.",
        "##...##.",
        "##...##.",
        "##...##.",
        "##...##.",
        "##...##.",
        "##...##."
    };

    private static final String[] PX_SEARCH = {
        ".####...",
        "#....#..",
        "#....#..",
        "#....#..",
        ".####...",
        "....##..",
        ".....##.",
        "......##"
    };

    private static final String[] PX_STAR = {
        "...#....",
        "...#....",
        "..###...",
        "########",
        ".######.",
        "..####..",
        ".##..##.",
        "#......#"
    };

    // ==== Registry ====

    public enum G {
        MODULES(PX_MODULES), BUILD(PX_BUILD), PRESETS(PX_PRESETS), STATUS(PX_STATUS),
        SETTINGS(PX_SETTINGS), HELP(PX_HELP), CROSSHAIR(PX_CROSSHAIR), MINE(PX_MINE),
        FARM(PX_FARM), STOP(PX_STOP), HEART(PX_HEART), HUNGER(PX_HUNGER),
        SHIELD(PX_SHIELD), BOLT(PX_BOLT), CLOCK(PX_CLOCK), DIAMOND(PX_DIAMOND),
        CUBE(PX_CUBE), PLAY(PX_ARROW_RIGHT), CHECK(PX_CHECK), X(PX_X_MARK),
        WARNING(PX_WARNING), PAUSE(PX_PAUSE), SEARCH(PX_SEARCH), STAR(PX_STAR);

        final String[] px;
        G(String[] px) { this.px = px; }
    }

    /**
     * Draw a glyph at integer size (each logical pixel = size screen px).
     * Crisp, no interpolation, single color pass.
     */
    public static void draw(DrawContext ctx, G g, int x, int y, int size, int color) {
        String[] map = g.px;
        for (int row = 0; row < 8; row++) {
            String line = map[row];
            int runStart = -1;
            for (int col = 0; col <= 8; col++) {
                boolean on = col < 8 && line.charAt(col) == '#';
                if (on && runStart < 0) runStart = col;
                else if (!on && runStart >= 0) {
                    ctx.fill(x + runStart * size, y + row * size,
                             x + col * size,     y + (row + 1) * size, color);
                    runStart = -1;
                }
            }
        }
    }

    /** Centered helper */
    public static void drawCentered(DrawContext ctx, G g, int centerX, int y, int size, int color) {
        draw(ctx, g, centerX - 4 * size, y, size, color);
    }
}
