package com.voidclient.feature.whispernet;

import com.voidclient.ui.VoidScreen;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.List;

/**
 * BLACK_MILK Feature 11 (WHISPER NET) + SILK_LACQUER Wave 1 — the peer
 * list screen.
 *
 * <p>Now shows the actual LAN peers heard (name, id, idle time, muted
 * state) instead of a bare count, and explains the multicast reality:
 * {@code net send} is broadcast — one message reaches every peer (the
 * plan's peer argument was accepted-but-ignored; this screen states the
 * truth instead of faking targeting).</p>
 */
public class WhisperNetScreen extends VoidScreen {

    private static final int PADDING = 18;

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
        int y = 48;

        // Header
        ctx.drawCenteredTextWithShadow(tr, Text.of("§l§dWHISPER NET"), cx, y, VoidRender.TEXT);
        y += 18;
        ctx.drawCenteredTextWithShadow(tr,
            Text.of("§7LAN-only · " + WhisperNet.GROUP + ":" + WhisperNet.PORT
                + " · ttl " + WhisperNet.TTL), cx, y, VoidRender.TEXT_2);
        y += 26;

        if (WhisperNet.isEnabled()) {
            ctx.drawCenteredTextWithShadow(tr,
                Text.of("§aONLINE §7· you are " + WhisperNet.selfId()), cx, y, VoidRender.TEXT);
            y += 20;

            List<WhisperNet.PeerView> peers = WhisperNet.peerList();
            if (peers.isEmpty()) {
                ctx.drawCenteredTextWithShadow(tr,
                    Text.of("§7No peers yet — anyone on this subnet with the mod "
                        + "and /voidfall net on will appear."), cx, y, VoidRender.TEXT_3);
                y += 16;
            } else {
                ctx.drawCenteredTextWithShadow(tr,
                    Text.of("§7Peers on this subnet (" + peers.size() + "):"),
                    cx, y, VoidRender.TEXT_2);
                y += 18;
                int shown = 0;
                for (WhisperNet.PeerView p : peers) {
                    if (shown++ >= 8) {
                        ctx.drawCenteredTextWithShadow(tr,
                            Text.of("§8… " + (peers.size() - 8) + " more"), cx, y, VoidRender.TEXT_3);
                        break;
                    }
                    String state = p.muted() ? " §c[muted]" : "";
                    String idle = p.idleSeconds() < 5 ? "now"
                        : p.idleSeconds() + "s ago";
                    ctx.drawCenteredTextWithShadow(tr,
                        Text.of("§f" + p.name() + " §8" + p.id()
                            + " §7· " + idle + state),
                        cx, y, VoidRender.TEXT_2);
                    y += 14;
                }
                y += 8;
            }
            ctx.drawCenteredTextWithShadow(tr,
                Text.of("§7send: /voidfall net send <message> §8(broadcast — reaches all peers)"),
                cx, y, VoidRender.TEXT_3);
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

        // Footer
        ctx.drawCenteredTextWithShadow(tr, Text.of("§8ESC close"),
            cx, this.height - 16, VoidRender.TEXT_3);
    }
}