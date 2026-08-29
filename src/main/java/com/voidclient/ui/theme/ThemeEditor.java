package com.voidclient.ui.theme;

import com.voidclient.visual.render.VoidRender;
import com.voidclient.module.ModuleSetting;
import com.voidclient.module.ModuleCategory;
import com.voidclient.config.VoidConfig;
import com.voidclient.VoidClientMod;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.awt.Color;

/**
 * PH10 10.6 - Theme Editor
 * VoidTheme accent picker with live preview
 */
public class ThemeEditor extends Screen {

    private TextFieldWidget hexField;
    private ButtonWidget applyButton;
    private ButtonWidget resetButton;
    private int previewColor;

    public ThemeEditor() {
        super(Text.of("Voidfall Theme Editor"));
        this.previewColor = VoidRender.COLOR_ACCENT;
    }

    @Override
    protected void init() {
        int centerX = width / 2;
        int centerY = height / 2;

        // Hex input field
        hexField = new TextFieldWidget(textRenderer, centerX - 100, centerY - 50, 200, 20, Text.of("Hex Color"));
        hexField.setText(String.format("#%06X", previewColor & 0xFFFFFF));
        hexField.setChangedListener(this::onColorChange);
        addSelectableChild(hexField);

        // Apply button
        applyButton = ButtonWidget.builder(Text.of("Apply"), b -> applyColor())
            .dimensions(centerX - 100, centerY - 20, 95, 20).build();
        addDrawableChild(applyButton);

        // Reset button
        resetButton = ButtonWidget.builder(Text.of("Reset"), b -> resetColor())
            .dimensions(centerX + 5, centerY - 20, 95, 20).build();
        addDrawableChild(resetButton);

        // Preset buttons
        String[] presets = {"#00D4AA", "#FF3B5C", "#FFB300", "#00E676", "#B8FFF2", "#00806A"};
        for (int i = 0; i < presets.length; i++) {
            String preset = presets[i];
            int x = centerX - 100 + (i % 3) * 65;
            int y = centerY + 15 + (i / 3) * 25;
            ButtonWidget btn = ButtonWidget.builder(Text.of("■"), b -> setPreset(preset))
                .dimensions(x, y, 60, 20).build();
            addDrawableChild(btn);
        }
    }

    private void onColorChange(String text) {
        try {
            String hex = text.startsWith("#") ? text.substring(1) : text;
            if (hex.length() == 6) {
                int color = Integer.parseInt(hex, 16);
                previewColor = 0xFF000000 | color;
            }
        } catch (Exception ignored) {}
    }

    private void applyColor() {
        try {
            String hex = hexField.getText().startsWith("#") ? hexField.getText().substring(1) : hexField.getText();
            if (hex.length() == 6) {
                int color = Integer.parseInt(hex, 16);
                int accentColor = 0xFF000000 | color;
                VoidRender.setAccentColor(accentColor);
                VoidConfig config = VoidConfig.getInstance();
                config.theme.accentColor = accentColor;
                config.save();
                previewColor = accentColor;
                if (client != null && client.player != null) {
                    client.player.sendMessage(Text.of("§a[Theme] §rAccent color updated to #" + hex), false);
                }
            }
        } catch (Exception e) {
            if (client != null && client.player != null) {
                client.player.sendMessage(Text.of("§c[Theme] §rInvalid hex color"), false);
            }
        }
    }

    private void resetColor() {
        previewColor = 0xFF00D4AA;
        hexField.setText("#00D4AA");
        applyColor();
    }

    private void setPreset(String hex) {
        hexField.setText(hex);
        applyColor();
    }

    @Override
    public void render(net.minecraft.client.gui.DrawContext ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx, mouseX, mouseY, delta);
        
        // Title
        ctx.drawCenteredTextWithShadow(textRenderer, "Voidfall Theme Editor", width / 2, height / 2 - 80, 0xFFFFFF);
        
        // Preview swatch
        int swatchX = width / 2 - 50;
        int swatchY = height / 2 + 60;
        ctx.fill(swatchX, swatchY, swatchX + 100, swatchY + 30, previewColor);
        ctx.drawBorder(swatchX, swatchY, 100, 30, 0xFFFFFFFF);
        
        // Current color text
        String colorText = String.format("#%06X", previewColor & 0xFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer, "Preview: " + colorText, width / 2, swatchY + 40, 0xAAAAAA);
        
        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}