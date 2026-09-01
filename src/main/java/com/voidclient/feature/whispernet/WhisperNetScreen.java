package com.voidclient.feature.whispernet;

import com.voidclient.ui.VoidScreen;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * BLACK_MILK Feature 11 (WHISPER NET) — the peer list screen.
 *
 * <p>Shows Whisper Net status (group/port/ttl), the local peers heard
 * on the LAN, and the enable/disable + warning flow. Simple, modal,
 * read-only except for the toggle.</p>
 */
public class WhisperNetScreen extends VoidScreen {

    public WhisperNetScreen() {
        super(Text.of("Whisper Net"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0xB8000000);
        VoidRender.voidBackdrop(ctx, this.width, this.height);
        var tr = this.textRenderer;
        int cx = this.width / 2;
        int y = 56;

        ctx.drawCenteredTextWithShadow(tr, Text.of("§l§dWHISPER NET"), cx, y, VoidRender.TEXT);
        y += 22;
        ctx.drawCenteredTextWithShadow(tr,
            Text.of("§7LAN-only chat · " + WhisperNet.GROUP + ":" + WhisperNet.PORT
                + " · ttl " + WhisperNet.TTL), cx, y, VoidRender.TEXT_2);
        y += 30;

        if (WhisperNet.isEnabled()) {
            ctx.drawCenteredTextWithShadow(tr, Text.of("§aONLINE §7— " + WhisperNet.peerCount()
                + " peer(s) heard on this subnet"), cx, y, VoidRender.TEXT);
            y += 18;
            ctx.drawCenteredTextWithShadow(tr,
                Text.of("§7Send from chat: /voidfall net send <peer> <message>"), cx, y, VoidRender.TEXT_3);
        } else {
            ctx.drawCenteredTextWithShadow(tr, Text.of("§7OFF (default)"), cx, y, VoidRender.TEXT_2);
            y += 18;
            ctx.drawCenteredTextWithShadow(tr,
                Text.of("\u00a7eWarning: enabling shares your chat name on the LOCAL network."),
                cx, y, VoidRender.WARN);
            y += 14;
            ctx.drawCenteredTextWithShadow(tr,
                Text.of("§7Never started on public servers. /voidfall net on to enable."),
                cx, y, VoidRender.TEXT_3);
        }
        y += 30;
        ctx.drawCenteredTextWithShadow(tr, Text.of("§8ESC close"), cx, y, VoidRender.TEXT_3);
    }
}