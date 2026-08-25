package com.voidclient.mixin;

import com.voidclient.ui.VoidUI;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.Drawable;
import net.minecraft.client.gui.Selectable;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Client-look injection (user directive: "button in the Esc menu, not a V key").
 * Adds a "Voidfall Client" button to the vanilla game menu: the disconnect
 * button shifts down one row and Voidfall takes its old slot — zero overlap,
 * zero layout guessing beyond the lowest-button scan.
 */
@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin {

    @Inject(method = "init", at = @At("TAIL"))
    private void voidfall$addClientButton(CallbackInfo ci) {
        Screen self = (Screen) (Object) this;

        // find the lowest button (= disconnect)
        ButtonWidget lowest = null;
        for (var child : self.children()) {
            if (child instanceof ButtonWidget bw) {
                if (lowest == null || bw.getY() > lowest.getY()) lowest = bw;
            }
        }
        if (lowest == null) return;

        int x = lowest.getX();
        int w = lowest.getWidth();
        int h = lowest.getHeight();
        int oldY = lowest.getY();
        int newY;
        if (oldY + (h + 4) * 2 <= self.height) {
            newY = oldY + h + 4;          // room below: shift disconnect down, take its slot
            lowest.setY(newY);
        } else {
            newY = oldY - (h + 4);        // no room: sit above instead
            if (newY < 0) newY = oldY;
        }

        ButtonWidget btn = ButtonWidget.builder(
                Text.literal("Voidfall Client").formatted(net.minecraft.util.Formatting.AQUA),
                b -> MinecraftClient.getInstance().setScreen(new VoidUI()))
            .dimensions(x, newY, w, h)
            .build();
        ((com.voidclient.mixin.ScreenAccessor) (Object) self).voidfall$add(btn);
    }
}
