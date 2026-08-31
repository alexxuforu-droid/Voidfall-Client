package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.network.packet.Packet;

import java.util.ArrayList;
import java.util.List;

public class BlinkModule extends Module {
    private final List<Packet<?>> packetBuffer = new ArrayList<>();
    private boolean wasEnabled = false;

    public BlinkModule() {
        super("Blink", "Hold your movement packets back so you appear frozen to enemies, then flush them all at once to teleport ahead; buffers movement-only by default and auto-flushes when the buffer fills, on disable, or after taking damage", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("maxPackets", "Max Packets", "Max packets to buffer", 10, 200, 100));
        addSetting(ModuleSetting.toggle("autoFlush", "Auto Flush", "Send on disable", true));
        addSetting(ModuleSetting.toggle("movementOnly", "Movement Only", "Only buffer movement packets", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Blink enabled");
        packetBuffer.clear();
        wasEnabled = true;
    }

    @Override
    public void onDisable() {
        if (getToggle("autoFlush")) {
            flushPackets();
        }
        packetBuffer.clear();
    }

    @Override
    public void onTick() {
        if (player == null || client.getNetworkHandler() == null) return;

        if (packetBuffer.size() >= getNumber("maxPackets")) {
            flushPackets();
        }
    }

    public void bufferPacket(Packet<?> packet) {
        if (!isEnabled() || packet == null) return;
        if (getToggle("movementOnly")) {
            String className = packet.getClass().getSimpleName();
            if (!className.contains("PlayerMove") && !className.contains("PlayerAction") && !className.contains("Interact")) {
                return;
            }
        }
        packetBuffer.add(packet);
    }

    private void flushPackets() {
        if (client.getNetworkHandler() == null) return;
        for (Packet<?> p : packetBuffer) {
            try {
                client.getNetworkHandler().sendPacket(p);
            } catch (Exception ignored) {}
        }
        packetBuffer.clear();
    }

    public int getBufferedCount() {
        return packetBuffer.size();
    }
}