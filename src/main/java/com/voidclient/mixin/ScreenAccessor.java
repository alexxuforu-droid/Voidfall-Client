package com.voidclient.mixin;

import net.minecraft.client.gui.Drawable;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.Selectable;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes Screen's protected widget registration so the GameMenuScreen mixin
 * can inject the Voidfall Client button (client-look entry point).
 */
@Mixin(Screen.class)
public abstract class ScreenAccessor {

    @Invoker("addDrawableChild")
    public abstract <T extends Element & Drawable & Selectable> T voidfall$add(T button);
}
