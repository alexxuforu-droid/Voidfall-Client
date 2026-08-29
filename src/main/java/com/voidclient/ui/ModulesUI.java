package com.voidclient.ui;

import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleManager;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.render.VoidGlyphs;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Soft modules browser — category grid with search, tabs, favorites.
 * Click a category to drill into the module list.
 */
public class ModulesUI extends VoidScreen {

    private ModuleManager moduleManager;
    private String searchQuery = "";
    private List<ModuleCategory> visibleCategories;
    private int scrollOffset = 0;
    private int hoveredButton = -1;
    private boolean searchFocused = false;

    private final Set<String> favorites = new HashSet<>();

    private int cols = 3;
    private int cardWidth = 140;
    private int cardHeight = 82;
    private int spacing = 12;

    private int selectedTab = 0; // 0 = Categories, 1 = Favorites

    public ModulesUI() {
        super(Text.of("Modules"));
        moduleManager = ModuleManager.getInstance();
        visibleCategories = new ArrayList<>();
        loadFavorites();
    }

    @Override
    protected void init() {
        super.init();
        updateVisibleCategories();
    }

    private void updateVisibleCategories() {
        visibleCategories.clear();

        if (selectedTab == 1) {
            for (ModuleCategory cat : ModuleCategory.values()) {
                for (Module m : moduleManager.getModulesByCategory(cat)) {
                    if (favorites.contains(m.getName())) {
                        if (!visibleCategories.contains(cat)) visibleCategories.add(cat);
                        break;
                    }
                }
            }
            return;
        }

        if (searchQuery.isEmpty()) {
            for (ModuleCategory cat : ModuleCategory.values()) visibleCategories.add(cat);
            return;
        }

        String query = searchQuery.toLowerCase();
        for (ModuleCategory cat : ModuleCategory.values()) {
            if (cat.getName().toLowerCase().contains(query)) {
                visibleCategories.add(cat);
                continue;
            }
            for (Module m : moduleManager.getModulesByCategory(cat)) {
                if (m.getName().toLowerCase().contains(query)
                    || m.getDescription().toLowerCase().contains(query)) {
                    visibleCategories.add(cat);
                    break;
                }
            }
        }
    }

    @Override
    protected void renderContent(DrawContext context, int mouseX, int mouseY, float delta) {
        VoidRender.updateAnimTime(delta * 0.05f);

        VoidRender.voidBackdrop(context, this.width, this.height);
        int overlayAlpha = (int) (200 * VoidRender.getCurrent().backgroundOpacity);
        context.fill(0, 0, this.width, this.height, (overlayAlpha << 24));

        int centerX = this.width / 2;

        // Tabs
        int tabWidth = 100;
        int tabY = 12;
        renderTab(context, centerX - tabWidth - 5, tabY, tabWidth, "Categories", selectedTab == 0, mouseX, mouseY);
        renderTab(context, centerX + 5, tabY, tabWidth, "Favorites", selectedTab == 1, mouseX, mouseY);

        // Search bar
        int searchWidth = 250;
        int searchX = centerX - searchWidth / 2;
        int searchY = 42;
        int searchHeight = 22;
        int searchBg = searchFocused
            ? VoidRender.withAlpha(VoidRender.COLOR_ACCENT, 28)
            : VoidRender.COLOR_SURFACE;
        VoidRender.softPanel(context, searchX, searchY, searchWidth, searchHeight, 9,
            searchBg, searchFocused ? VoidRender.COLOR_ACCENT : VoidRender.COLOR_BORDER);
        String displayText = searchQuery.isEmpty() ? (searchFocused ? "" : "Search modules...") : searchQuery;
        int textColor = searchQuery.isEmpty() && !searchFocused
            ? VoidRender.COLOR_TEXT_SECONDARY
            : VoidRender.COLOR_TEXT;
        context.drawTextWithShadow(this.textRenderer, Text.of(displayText), searchX + 10, searchY + 7, textColor);
        context.drawTextWithShadow(this.textRenderer, Text.of("\u00a77\u2315"),
            searchX + searchWidth - 18, searchY + 7, VoidRender.COLOR_TEXT_SECONDARY);

        // Category grid
        hoveredButton = -1;
        int totalWidth = cols * cardWidth + (cols - 1) * spacing;
        int startX = centerX - totalWidth / 2;
        int startY = 78 - scrollOffset;

        for (int i = 0; i < visibleCategories.size(); i++) {
            ModuleCategory cat = visibleCategories.get(i);
            int col = i % cols;
            int row = i / cols;
            int x = startX + col * (cardWidth + spacing);
            int y = startY + row * (cardHeight + spacing);
            if (y + cardHeight < 70 || y > this.height - 50) continue;

            boolean hover = inBox(mouseX, mouseY, x, y, cardWidth, cardHeight);
            if (hover) hoveredButton = i;

            int total = moduleManager.getModulesByCategory(cat).size();
            int active = (int) moduleManager.getModulesByCategory(cat).stream()
                .filter(Module::isEnabled).count();

            float hv = VoidRender.panel("modules:category:" + cat.name(),
                context, x, y, cardWidth, cardHeight, hover, false);

            VoidGlyphs.drawCentered(context, categoryGlyph(cat), x + cardWidth / 2, y + 8, 2,
                hover ? VoidRender.ACCENT : VoidRender.TEXT_2);
            context.drawCenteredTextWithShadow(this.textRenderer, Text.of(cat.getName()),
                x + cardWidth / 2, y + 30, VoidRender.mix(VoidRender.TEXT_2, VoidRender.TEXT, hv));
            context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a77" + total + " modules"),
                x + cardWidth / 2, y + 42, VoidRender.COLOR_TEXT_SECONDARY);

            // soft progress bar
            float progress = total > 0 ? (float) active / total : 0f;
            VoidRender.softBar(context, x + 10, y + 56, cardWidth - 20, 6, progress,
                active > 0 ? VoidRender.COLOR_SUCCESS : VoidRender.COLOR_TEXT_SECONDARY);
            context.drawCenteredTextWithShadow(this.textRenderer,
                Text.of(active > 0 ? "\u00a7a" + active + " active" : "\u00a77none active"),
                x + cardWidth / 2, y + 68, active > 0 ? VoidRender.COLOR_SUCCESS : VoidRender.COLOR_TEXT_SECONDARY);
        }

        // Footer
        int btnY = this.height - 40;
        renderBackButton(context, mouseX, mouseY);

        int totalActive = (int) moduleManager.getModules().stream().filter(Module::isEnabled).count();
        context.drawCenteredTextWithShadow(this.textRenderer,
            Text.of("\u00a77" + totalActive + "/" + moduleManager.getModules().size() + " active"),
            centerX, btnY + 8, VoidRender.COLOR_TEXT);
    }

    private void renderTab(DrawContext context, int x, int y, int w, String text,
                           boolean selected, int mouseX, int mouseY) {
        boolean hover = inBox(mouseX, mouseY, x, y, w, 22);
        float hv = VoidRender.panel("modules:tab:" + text, context, x, y, w, 22, hover || selected, selected);
        int textCol = selected ? VoidRender.COLOR_ACCENT
            : VoidRender.mix(VoidRender.COLOR_TEXT_SECONDARY, VoidRender.COLOR_TEXT, hv);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of(text), x + w / 2, y + 7, textCol);
    }

    private VoidGlyphs.G categoryGlyph(ModuleCategory category) {
        return switch (category) {
            case COMBAT -> VoidGlyphs.G.CROSSHAIR;
            case MINING -> VoidGlyphs.G.MINE;
            case MOVEMENT -> VoidGlyphs.G.PLAY;
            case TRAVEL -> VoidGlyphs.G.PLAY;
            case SAFETY -> VoidGlyphs.G.SHIELD;
            case STORAGE, UTILITY, VISUAL -> VoidGlyphs.G.MODULES;
        };
    }

    private void renderBackButton(DrawContext context, int mouseX, int mouseY) {
        int x = 10, y = this.height - 40;
        boolean hover = inBox(mouseX, mouseY, x, y, 60, 25);
        VoidRender.softButton("modules:back", context, this.textRenderer, x, y, 60, 25, "\u2190 BACK", hover, true);
    }

    private static boolean inBox(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int centerX = this.width / 2;
            int tabWidth = 100;
            int tabY = 12;

            if (inBox(mouseX, mouseY, centerX - tabWidth - 5, tabY, tabWidth, 22)) {
                SoundManager.getInstance().playClick();
                selectedTab = 0;
                searchQuery = "";
                updateVisibleCategories();
                return true;
            }
            if (inBox(mouseX, mouseY, centerX + 5, tabY, tabWidth, 22)) {
                SoundManager.getInstance().playClick();
                selectedTab = 1;
                searchQuery = "";
                updateVisibleCategories();
                return true;
            }

            int searchWidth = 250;
            int searchX = centerX - searchWidth / 2;
            if (inBox(mouseX, mouseY, searchX, 42, searchWidth, 22)) {
                searchFocused = true;
                return true;
            } else {
                searchFocused = false;
            }

            if (inBox(mouseX, mouseY, 10, this.height - 40, 60, 25)) {
                SoundManager.getInstance().playClick();
                close();
                client.setScreen(new VoidUI());
                return true;
            }

            if (hoveredButton >= 0 && hoveredButton < visibleCategories.size()) {
                SoundManager.getInstance().playClick();
                ModuleCategory selected = visibleCategories.get(hoveredButton);
                close();
                client.setScreen(new ModuleListUI(selected));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchFocused) {
            if (keyCode == 259) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                    updateVisibleCategories();
                }
                return true;
            } else if (keyCode == 256) {
                searchFocused = false;
                return true;
            } else if (keyCode == 257 || keyCode == 335) {
                searchFocused = false;
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (searchFocused && chr >= 32 && chr < 127) {
            searchQuery += chr;
            updateVisibleCategories();
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scrollOffset -= (int) (verticalAmount * 20);
        scrollOffset = Math.max(0, scrollOffset);
        int maxScroll = Math.max(0,
            ((visibleCategories.size() - 1) / cols + 1) * (cardHeight + spacing) - (this.height - 120));
        scrollOffset = Math.min(scrollOffset, maxScroll);
        return true;
    }

    private void loadFavorites() {
        try {
            var path = net.fabricmc.loader.api.FabricLoader.getInstance()
                .getConfigDir().resolve("voidclient/favorites.txt");
            if (java.nio.file.Files.exists(path)) {
                favorites.addAll(java.nio.file.Files.readAllLines(path));
            }
        } catch (Exception ignored) {}
    }

    public void saveFavorites() {
        try {
            var path = net.fabricmc.loader.api.FabricLoader.getInstance()
                .getConfigDir().resolve("voidclient/favorites.txt");
            java.nio.file.Files.createDirectories(path.getParent());
            java.nio.file.Files.write(path, new ArrayList<>(favorites));
        } catch (Exception ignored) {}
    }

    public void toggleFavorite(String moduleName) {
        if (favorites.contains(moduleName)) favorites.remove(moduleName);
        else favorites.add(moduleName);
        saveFavorites();
    }

    public Set<String> getFavorites() { return favorites; }

    @Override
    public boolean shouldPause() { return false; }
}