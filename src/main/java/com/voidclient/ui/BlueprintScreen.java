package com.voidclient.ui;

import com.voidclient.VoidClientMod;
import com.voidclient.build.BlueprintSystem;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.io.File;
import java.util.List;

/**
 * Blueprint Screen - User-friendly interface for managing and building blueprints.
 * Usage:
 * 1. Open with /voidfall blueprint or from main UI
 * 2. Browse templates (built-in + imported)
 * 3. Click "Preview" to see ghost blocks at your position
 * 4. Use arrow keys to rotate/mirror/elevate
 * 5. Click "Build" to start auto-building
 * 6. Materials auto-listed; click "Collect" to fetch from storage
 */
public class BlueprintScreen extends VoidScreen {

    private static final int PANEL_WIDTH = 220;
    private static final int ITEM_HEIGHT = 22;
    private int scrollOffset = 0;
    private String selectedBlueprint = null;
    private boolean previewMode = false;
    private int previewRotation = 0;
    private boolean previewMirrored = false;
    private int previewElevation = 0;

    private final BlueprintSystem blueprintSystem = BlueprintSystem.getInstance();

    public BlueprintScreen() {
        super(Text.of("§5§l[VOID] §dBlueprint Builder"));
    }

    @Override
    protected void init() {
        int centerX = width / 2;
        int centerY = height / 2;
        
        // Left panel: blueprint list
        // Right panel: controls
        
        // Close button
        addDrawableChild(ButtonWidget.builder(Text.of("§cClose"), b -> close())
            .dimensions(width - 80, 10, 70, 20).build());
        
        // Preview toggle
        addDrawableChild(ButtonWidget.builder(Text.of(previewMode ? "§aStop Preview" : "§bPreview"), b -> togglePreview())
            .dimensions(centerX - 100, height - 40, 90, 20).build());
        
        // Build button
        addDrawableChild(ButtonWidget.builder(Text.of("§aBuild"), b -> startBuild())
            .dimensions(centerX + 10, height - 40, 90, 20).build());
        
        // Rotate buttons
        addDrawableChild(ButtonWidget.builder(Text.of("↶"), b -> rotatePreview(-90))
            .dimensions(centerX - 150, height - 70, 30, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.of("↷"), b -> rotatePreview(90))
            .dimensions(centerX - 110, height - 70, 30, 20).build());
        
        // Mirror
        addDrawableChild(ButtonWidget.builder(Text.of(previewMirrored ? "§aMirrored" : "Mirror"), b -> toggleMirror())
            .dimensions(centerX - 70, height - 70, 70, 20).build());
        
        // Elevation
        addDrawableChild(ButtonWidget.builder(Text.of("§b↑"), b -> adjustElevation(1))
            .dimensions(centerX + 10, height - 70, 30, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.of("§b↓"), b -> adjustElevation(-1))
            .dimensions(centerX + 45, height - 70, 30, 20).build());
        
        // Collect materials
        addDrawableChild(ButtonWidget.builder(Text.of("§eCollect Materials"), b -> collectMaterials())
            .dimensions(centerX - 150, height - 100, 140, 20).build());
        
        // Import file
        addDrawableChild(ButtonWidget.builder(Text.of("§6Import .schematic/.litematic"), b -> importFile())
            .dimensions(centerX + 10, height - 100, 180, 20).build());
    }

        protected void renderContent(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        
        // Title
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, 0xFF00FFAA);
        
        // Left panel: Blueprint list
        renderBlueprintList(context, mouseX, mouseY);
        
        // Right panel: Details
        renderDetails(context);
        
        // Preview info
        if (previewMode) {
            renderPreviewInfo(context);
        }
        
        renderWidgets(context, mouseX, mouseY, delta);
    }

    private void renderBlueprintList(DrawContext context, int mouseX, int mouseY) {
        int x = 10, y = 35;
        int panelWidth = PANEL_WIDTH;
        int panelHeight = height - 120;
        
        // Panel background
        context.fill(x, y, x + panelWidth, y + panelHeight, 0xAA000000);
        context.drawBorder(x, y, panelWidth, panelHeight, 0xFF555555);
        
        // Header
        context.drawTextWithShadow(textRenderer, Text.of("§lBlueprints"), x + 5, y + 5, 0xFFFFFF);
        
        List<BlueprintSystem.Blueprint> blueprints = blueprintSystem.getBlueprints().stream().toList();
        
        for (int i = scrollOffset; i < blueprints.size() && i < scrollOffset + (panelHeight - 15) / ITEM_HEIGHT; i++) {
            BlueprintSystem.Blueprint bp = blueprints.get(i);
            int itemY = y + 20 + (i - scrollOffset) * ITEM_HEIGHT;
            
            boolean selected = bp.name.equals(selectedBlueprint);
            boolean hovered = mouseX >= x && mouseX <= x + panelWidth && mouseY >= itemY && mouseY <= itemY + ITEM_HEIGHT;
            
            int bgColor = selected ? 0xAA00AAFF : (hovered ? 0xAA555555 : 0x00000000);
            context.fill(x + 1, itemY, x + panelWidth - 1, itemY + ITEM_HEIGHT, bgColor);
            
            String label = bp.name + " §7(" + bp.width + "x" + bp.height + "x" + bp.depth + ")";
            context.drawTextWithShadow(textRenderer, Text.of(label), x + 5, itemY + 3, 0xFFFFFF);
            
            if (bp.materialCounts != null) {
                int totalBlocks = bp.materialCounts.values().stream().mapToInt(Integer::intValue).sum();
                context.drawTextWithShadow(textRenderer, Text.of("§7" + totalBlocks + " blocks"), x + 5, itemY + 12, 0xAAAAAA);
            }
        }
        
        // Scroll indicator
        if (blueprints.size() > (panelHeight - 15) / ITEM_HEIGHT) {
            String scrollInfo = "§7" + (scrollOffset + 1) + "-" + Math.min(blueprints.size(), scrollOffset + (panelHeight - 15) / ITEM_HEIGHT) + " of " + blueprints.size();
            context.drawTextWithShadow(textRenderer, Text.of(scrollInfo), x + 5, y + panelHeight - 12, 0x888888);
        }
    }

    private void renderDetails(DrawContext context) {
        if (selectedBlueprint == null) return;
        
        BlueprintSystem.Blueprint bp = blueprintSystem.getBlueprint(selectedBlueprint);
        if (bp == null) return;
        
        int x = width - 230, y = 35;
        
        context.fill(x, y, x + 220, y + 180, 0xAA000000);
        context.drawBorder(x, y, 220, 180, 0xFF555555);
        
        context.drawTextWithShadow(textRenderer, Text.of("§l" + bp.name), x + 5, y + 5, 0xFF00FFAA);
        context.drawTextWithShadow(textRenderer, Text.of("§7" + bp.description), x + 5, y + 20, 0xAAAAAA);
        context.drawTextWithShadow(textRenderer, Text.of("§7Size: §f" + bp.width + "x" + bp.height + "x" + bp.depth), x + 5, y + 35, 0xAAAAAA);
        context.drawTextWithShadow(textRenderer, Text.of("§7Author: §f" + bp.author), x + 5, y + 47, 0x888888);
        
        // Material list
        context.drawTextWithShadow(textRenderer, Text.of("§lMaterials:"), x + 5, y + 65, 0xFFFF00);
        if (bp.materialCounts != null) {
            int matY = y + 77;
            for (var entry : bp.materialCounts.entrySet()) {
                if (matY > y + 160) break;
                String name = entry.getKey().getName().getString();
                context.drawTextWithShadow(textRenderer, Text.of("§f" + entry.getValue() + "x §7" + name), x + 10, matY, 0xFFFFFF);
                matY += 12;
            }
        }
    }

    private void renderPreviewInfo(DrawContext context) {
        String info = "§bPreview Mode §7| §bRotation: §f" + previewRotation + "° §7| §bMirror: §f" + (previewMirrored ? "Yes" : "No") + " §7| §bElevation: §f" + previewElevation;
        context.drawCenteredTextWithShadow(textRenderer, Text.of(info), width / 2, 30, 0xFF00FFAA);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Click on blueprint list
        int x = 10, y = 35;
        int panelWidth = PANEL_WIDTH;
        int panelHeight = height - 120;
        
        if (mouseX >= x && mouseX <= x + panelWidth && mouseY >= y && mouseY <= y + panelHeight) {
            List<BlueprintSystem.Blueprint> blueprints = blueprintSystem.getBlueprints().stream().toList();
            int itemIndex = (int) ((mouseY - y - 20) / ITEM_HEIGHT) + scrollOffset;
            if (itemIndex >= 0 && itemIndex < blueprints.size()) {
                selectedBlueprint = blueprints.get(itemIndex).name;
                return true;
            }
        }
        
        // Scroll
        if (button == 0) {
            if (mouseX >= x && mouseX <= x + panelWidth && mouseY >= y && mouseY <= y + panelHeight) {
                // Scroll handled by mouseScrolled
            }
        }
        
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int x = 10, y = 35;
        int panelWidth = PANEL_WIDTH;
        int panelHeight = height - 120;
        
        if (mouseX >= x && mouseX <= x + panelWidth && mouseY >= y && mouseY <= y + panelHeight) {
            List<BlueprintSystem.Blueprint> blueprints = blueprintSystem.getBlueprints().stream().toList();
            int maxVisible = (panelHeight - 15) / ITEM_HEIGHT;
            scrollOffset = Math.max(0, Math.min(blueprints.size() - maxVisible, scrollOffset - (int) verticalAmount));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (previewMode) {
            switch (keyCode) {
                case 263 -> rotatePreview(-90); // Left arrow
                case 262 -> rotatePreview(90);  // Right arrow
                case 265 -> adjustElevation(1); // Up arrow
                case 264 -> adjustElevation(-1); // Down arrow
                case 256 -> close(); // Escape
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void togglePreview() {
        if (selectedBlueprint == null) return;
        
        BlueprintSystem.Blueprint bp = blueprintSystem.getBlueprint(selectedBlueprint);
        if (bp == null) return;
        
        if (!previewMode) {
            BlockPos pos = MinecraftClient.getInstance().player.getBlockPos();
            blueprintSystem.startPreview(bp, pos);
            previewMode = true;
        } else {
            blueprintSystem.stopPreview();
            previewMode = false;
        }
    }

    private void startBuild() {
        if (selectedBlueprint == null || !previewMode) return;
        
        BlueprintSystem.Blueprint bp = blueprintSystem.getBlueprint(selectedBlueprint);
        if (bp == null) return;
        
        BlockPos pos = MinecraftClient.getInstance().player.getBlockPos();
        if (blueprintSystem.startBuild(bp, pos)) {
            // Find the blueprint builder module and enable it
            Module module = ModuleManager.getInstance().getModule("Blueprint Builder");
            if (module != null) module.enable();
            close();
        }
    }

    private void rotatePreview(int degrees) {
        blueprintSystem.rotatePreview(degrees);
        previewRotation = (previewRotation + degrees) % 360;
        if (previewRotation < 0) previewRotation += 360;
    }

    private void toggleMirror() {
        blueprintSystem.toggleMirror();
        previewMirrored = !previewMirrored;
    }

    private void adjustElevation(int delta) {
        blueprintSystem.adjustElevation(delta);
        previewElevation += delta;
    }

    private void collectMaterials() {
        if (selectedBlueprint == null) return;
        
        BlueprintSystem.Blueprint bp = blueprintSystem.getBlueprint(selectedBlueprint);
        if (bp == null) return;
        
        // Enable storage modules to collect materials
        ModuleManager mgr = ModuleManager.getInstance();
        mgr.enableModule("Shulker Load");
        mgr.enableModule("Deposit");
        mgr.enableModule("Withdraw");
        
        VoidClientMod.LOGGER.info("Attempting to collect materials for: " + bp.name);
    }

    private void importFile() {
        // In a real implementation, this would open a file picker
        // For now, just log
        VoidClientMod.LOGGER.info("File import not yet implemented - place .schematic/.litematic files in config/voidclient/schematics/");
    }
}