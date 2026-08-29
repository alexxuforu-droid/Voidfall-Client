package com.voidclient.ui;

import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleManager;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.render.VoidGlyphs;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ModulesUI extends VoidScreen {

    private ModuleManager moduleManager;
    private String searchQuery = "";
    private List<ModuleCategory> visibleCategories;
    private int scrollOffset = 0;
    private int savedMouseX, savedMouseY;
    private int hoveredButton = -1;
    private boolean searchFocused = false;

    // Favorites
    private Set<String> favorites = new HashSet<>();

    // Layout constants
    private int cols = 3;
    private int cardWidth = 140;
    private int cardHeight = 82;
    private int spacing = 12;

    // Tabs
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
            // Favorites tab - show categories that have favorited modules
            for (ModuleCategory cat : ModuleCategory.values()) {
                for (Module m : moduleManager.getModulesByCategory(cat)) {
                    if (favorites.contains(m.getName())) {
                        if (!visibleCategories.contains(cat)) {
                            visibleCategories.add(cat);
                        }
                        break;
                    }
                }
            }
            return;
        }

        if (searchQuery.isEmpty()) {
            for (ModuleCategory cat : ModuleCategory.values()) {
                visibleCategories.add(cat);
            }
            return;
        }

        // Search across category names AND module names + descriptions
        String query = searchQuery.toLowerCase();
        for (ModuleCategory cat : ModuleCategory.values()) {
            // Match category name
            if (cat.getName().toLowerCase().contains(query)) {
                visibleCategories.add(cat);
                continue;
            }
            // Match any module name or description in this category
            for (Module m : moduleManager.getModulesByCategory(cat)) {
                if (m.getName().toLowerCase().contains(query) ||
                    m.getDescription().toLowerCase().contains(query)) {
                    visibleCategories.add(cat);
                    break;
                }
            }
        }
    }

        protected void renderContent(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, float delta) {
        savedMouseX = mouseX;
        savedMouseY = mouseY;
        VoidRender.updateAnimTime(delta * 0.05f);

        VoidRender.voidBackdrop(context, this.width, this.height);
        int overlayAlpha = (int) (200 * VoidRender.getCurrent().backgroundOpacity);
        context.fill(0, 0, this.width, this.height, (overlayAlpha << 24));

        int centerX = this.width / 2;

        // Tab buttons
        int tabWidth = 100;
        int tabY = 12;
        renderTab(context, centerX - tabWidth - 5, tabY, tabWidth, "Categories", selectedTab == 0);
        renderTab(context, centerX + 5, tabY, tabWidth, "Favorites", selectedTab == 1);

        // Search bar
        int searchWidth = 250;
        int searchX = centerX - searchWidth / 2;
        int searchY = 42;
        int searchHeight = 20;

        int searchBg = searchFocused ? VoidRender.withAlpha(VoidRender.COLOR_ACCENT, 28) : VoidRender.COLOR_SURFACE;
        VoidRender.drawRoundedRectWithBorder(context, searchX, searchY, searchWidth, searchHeight, 6,
            searchBg, searchFocused ? VoidRender.COLOR_ACCENT : VoidRender.COLOR_BORDER);

        String displayText = searchQuery.isEmpty() ? (searchFocused ? "" : "Search modules...") : searchQuery;
        int textColor = searchQuery.isEmpty() && !searchFocused ? VoidRender.COLOR_TEXT_SECONDARY : VoidRender.COLOR_TEXT;
        context.drawTextWithShadow(this.textRenderer, Text.of(displayText), searchX + 8, searchY + 6, textColor);

        // Search icon
        context.drawTextWithShadow(this.textRenderer, Text.of("\u00a77\u2315"), searchX + searchWidth - 18, searchY + 6, VoidRender.COLOR_TEXT_SECONDARY);

        // Category grid
        hoveredButton = -1;
        int totalWidth = cols * cardWidth + (cols - 1) * spacing;
        int startX = centerX - totalWidth / 2;
        int startY = 72 - scrollOffset;

        for (int i = 0; i < visibleCategories.size(); i++) {
            ModuleCategory cat = visibleCategories.get(i);
            int col = i % cols;
            int row = i / cols;

            int x = startX + col * (cardWidth + spacing);
            int y = startY + row * (cardHeight + spacing);

            if (y + cardHeight < 55 || y > this.height - 45) continue;

            boolean hover = mouseX >= x && mouseX <= x + cardWidth && mouseY >= y && mouseY <= y + cardHeight;
            if (hover) hoveredButton = i;

            int total = moduleManager.getModulesByCategory(cat).size();
            int active = (int) moduleManager.getModulesByCategory(cat).stream().filter(Module::isEnabled).count();

            // Card background
            float hv = VoidRender.panel("modules:category:" + cat.name(), context, x, y, cardWidth, cardHeight, hover, false);

            // Icon + name
            VoidGlyphs.drawCentered(context, categoryGlyph(cat), x + cardWidth / 2, y + 8, 2,
                hover ? VoidRender.ACCENT : VoidRender.TEXT_2);
            context.drawCenteredTextWithShadow(this.textRenderer, Text.of(cat.getName()), x + cardWidth / 2, y + 28,
                VoidRender.mix(VoidRender.TEXT_2, VoidRender.TEXT, hv));
            context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a77" + total + " modules"), x + cardWidth / 2, y + 40, VoidRender.COLOR_TEXT_SECONDARY);

            // Progress bar
            float progress = total > 0 ? (float) active / total : 0;
            VoidRender.drawProgressBar(context, x + 10, y + 55, cardWidth - 20, 6, progress,
                VoidRender.COLOR_BORDER, active > 0 ? VoidRender.COLOR_SUCCESS : VoidRender.COLOR_TEXT_SECONDARY);
            context.drawCenteredTextWithShadow(this.textRenderer,
                Text.of(active > 0 ? "\u00a7a" + active + " active" : "\u00a77none active"),
                x + cardWidth / 2, y + 66, active > 0 ? VoidRender.COLOR_SUCCESS : VoidRender.COLOR_TEXT_SECONDARY);
        }

        // Bottom bar
        int btnY = this.height - 40;
        renderBackButton(context);

        // Module count
        int totalActive = (int) moduleManager.getModules().stream().filter(Module::isEnabled).count();
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a77" + totalActive + "/" + moduleManager.getModules().size() + " active"), centerX, btnY + 5, VoidRender.COLOR_TEXT);
    }

    private void renderTab(net.minecraft.client.gui.DrawContext context, int x, int y, int w, String text, boolean selected) {
        float hv = VoidRender.panel("modules:tab:" + text, context, x, y, w, 22, selected, selected);
        int textCol = selected ? VoidRender.COLOR_ACCENT : VoidRender.mix(VoidRender.COLOR_TEXT_SECONDARY, VoidRender.COLOR_TEXT, hv);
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

    private void renderBackButton(net.minecraft.client.gui.DrawContext context) {
        int x = 10, y = this.height - 40;
        boolean hover = savedMouseX >= x && savedMouseX <= x + 60 && savedMouseY >= y && savedMouseY <= y + 25;
        int bg = hover ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE;
        VoidRender.drawRoundedRectWithBorder(context, x, y, 60, 25, 6, bg, VoidRender.COLOR_BORDER);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a7c\u2190 Back"), x + 30, y + 8, VoidRender.COLOR_TEXT);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            // Tab clicks
            int centerX = this.width / 2;
            int tabWidth = 100;
            int tabY = 12;

            if (mouseX >= centerX - tabWidth - 5 && mouseX <= centerX - 5 && mouseY >= tabY && mouseY <= tabY + 22) {
                SoundManager.getInstance().playClick();
                selectedTab = 0;
                searchQuery = "";
                updateVisibleCategories();
                return true;
            }
            if (mouseX >= centerX + 5 && mouseX <= centerX + tabWidth + 5 && mouseY >= tabY && mouseY <= tabY + 22) {
                SoundManager.getInstance().playClick();
                selectedTab = 1;
                searchQuery = "";
                updateVisibleCategories();
                return true;
            }

            // Search bar click
            int searchWidth = 250;
            int searchX = centerX - searchWidth / 2;
            if (mouseX >= searchX && mouseX <= searchX + searchWidth && mouseY >= 42 && mouseY <= 62) {
                searchFocused = true;
                return true;
            } else {
                searchFocused = false;
            }

            // Back button
            if (mouseX >= 10 && mouseX <= 70 && mouseY >= this.height - 40 && mouseY <= this.height - 15) {
                SoundManager.getInstance().playClick();
                close();
                client.setScreen(new VoidUI());
                return true;
            }

            // Category cards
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
            if (keyCode == 259) { // Backspace
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                    updateVisibleCategories();
                }
                return true;
            } else if (keyCode == 256) { // Escape
                searchFocused = false;
                return true;
            } else if (keyCode == 257 || keyCode == 335) { // Enter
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
        int maxScroll = Math.max(0, ((visibleCategories.size() - 1) / cols + 1) * (cardHeight + spacing) - (this.height - 120));
        scrollOffset = Math.min(scrollOffset, maxScroll);
        return true;
    }

    // Favorites persistence
    private void loadFavorites() {
        try {
            var config = com.voidclient.config.VoidConfig.getInstance();
            // Simple: load from a text file
            var path = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("voidclient/favorites.txt");
            if (java.nio.file.Files.exists(path)) {
                var lines = java.nio.file.Files.readAllLines(path);
                favorites.addAll(lines);
            }
        } catch (Exception e) {
            // Ignore
        }
    }

    public void saveFavorites() {
        try {
            var path = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("voidclient/favorites.txt");
            java.nio.file.Files.createDirectories(path.getParent());
            java.nio.file.Files.write(path, new ArrayList<>(favorites));
        } catch (Exception e) {
            // Ignore
        }
    }

    public void toggleFavorite(String moduleName) {
        if (favorites.contains(moduleName)) {
            favorites.remove(moduleName);
        } else {
            favorites.add(moduleName);
        }
        saveFavorites();
    }

    public Set<String> getFavorites() { return favorites; }

    @Override
    public boolean shouldPause() { return false; }
}
