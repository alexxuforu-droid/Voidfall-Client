package com.voidclient.feature.whispernet;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;

import java.net.DatagramPacket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.SocketTimeoutException;
import java.net.NetworkInterface;
import java.util.Enumeration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * BLACK_MILK Feature 11 (WHISPER NET) — LAN peer chat over UDP multicast.
 *
 * <p>»Peer-to-peer chat over LAN via UDP multicast on
 * 239.255.42.42:4242 (TTL=1). Players in the same subnet who have the
 * mod can chat without a server plugin.« Default OFF with a big warning
 * on first enable (the plan's public-Wi-Fi risk); TTL=1 keeps packets
 * on the local subnet; the net stack is never started when joined to a
 * public server (the plan's single-player policy hard-lock).</p>
 *
 * <p>Wire format (JSON lines, max 512 bytes): {v, type: "hello"|"msg"|
 * "bye", id, name, text}. Anti-spam: 5 msgs/sec/peer, auto-mute
 * offenders (the plan's risk note).</p>
 */
public final class WhisperNet {

    private WhisperNet() {}

    public static final String GROUP = "239.255.42.42";
    public static final int PORT = 4242;
    /** TTL=1 — packets never leave the local subnet. */
    public static final int TTL = 1;
    /** Rate cap per the plan: 5/sec/peer, then auto-mute. */
    static final int MSG_PER_SEC = 5;
    static final int RATE_WINDOW_MS = 1000;

    /** One LAN peer. */
    public static class Peer {
        public final String id;
        public String name;
        public long lastSeen;
        public long mutedUntil;
        Peer(String id, String name) { this.id = id; this.name = name; }
    }

    // ---------------- state ----------------

    private static final String selfId = UUID.randomUUID().toString().substring(0, 8);
    private static volatile boolean enabled;
    private static volatile boolean warnedOnce;
    private static MulticastSocket socket;
    private static Thread listener;
    private static final Map<String, Peer> peers = new ConcurrentHashMap<>();
    // spam windows: peerId -> {windowStart, count, muteStrikes}
    private static final Map<String, long[]> rateWindows = new ConcurrentHashMap<>();
    private static long lastHelloAt;

    // ---------------- lifecycle ----------------

    /** Toggle. Returns null on success, an error string on refusal. */
    public static synchronized String setEnabled(boolean want, boolean acknowledgeWarning) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (want) {
                // The plan's single-player policy: the net stack is NEVER
                // started when joined to a non-LAN server.
                if (mc != null && !mc.isInSingleplayer()
                    && (mc.getCurrentServerEntry() != null
                        && !isLanAddress(mc.getCurrentServerEntry().address))) {
                    return "Whisper Net is LAN/singleplayer-only — not started on public servers.";
                }
                if (!acknowledgeWarning && !warnedOnce) {
                    warnedOnce = true;
                    return "WARN: Whisper Net sends your chat name over the LOCAL network. "
                        + "Enable again to acknowledge.";
                }
                start();
                enabled = true;
                return null;
            }
            stop();
            enabled = false;
            return null;
        } catch (Throwable t) {
            enabled = false;
            stop();
            return "Whisper Net failed: " + t.getMessage();
        }
    }

    /** Heuristic: bare hostnames / 127.* / 192.168.* / 10.* / 172.16-31.* = LAN. */
    static boolean isLanAddress(String address) {
        if (address == null) return true; // bare "localhost" style
        String a = address.toLowerCase(java.util.Locale.ROOT);
        if (a.contains("localhost")) return true;
        if (a.startsWith("127.")) return true;
        if (a.startsWith("192.168.")) return true;
        if (a.startsWith("10.")) return true;
        if (a.startsWith("172.")) {
            try {
                int second = Integer.parseInt(a.substring(4, a.indexOf('.', 4) < 0 ? a.length() : a.indexOf('.', 4)));
                return second >= 16 && second <= 31;
            } catch (Exception e) {
                return false;
            }
        }
        // A bare hostname with no dot is likely a LAN machine name.
        return !a.contains(".") && !a.isBlank();
    }

    private static void start() throws Exception {
        if (socket != null) return;
        socket = new MulticastSocket(null);
        socket.bind(new InetSocketAddress(PORT));
        socket.setTimeToLive(TTL);
        InetAddress group = InetAddress.getByName(GROUP);
        socket.joinGroup(group);
        listener = new Thread(WhisperNet::listenLoop, "Voidfall-WhisperNet");
        listener.setDaemon(true);
        listener.start();
        send("hello", "");
        VoidClientMod.LOGGER.info("[WhisperNet] joined " + GROUP + ":" + PORT + " (ttl " + TTL + ")");
    }

    private static void stop() {
        try {
            if (socket != null) {
                send("bye", "");
                socket.close();
            }
        } catch (Throwable ignored) {}
        socket = null;
        listener = null;
        peers.clear();
    }

    // ---------------- listen ----------------

    private static void listenLoop() {
        byte[] buf = new byte[512];
        while (enabled && socket != null && !socket.isClosed()) {
            try {
                DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                socket.receive(pkt);
                String json = new String(pkt.getData(), 0, pkt.getLength(),
                    java.nio.charset.StandardCharsets.UTF_8);
                handlePacket(json);
            } catch (SocketTimeoutException ignored) {
            } catch (Throwable ignored) {
                // A single bad packet never kills the listener.
                try { Thread.sleep(50); } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private static void handlePacket(String json) {
        try {
            var obj = com.voidclient.config.VoidConfig.GSON.fromJson(json, java.util.Map.class);
            if (obj == null) return;
            String id = String.valueOf(obj.get("id"));
            if (id.equals(selfId)) return; // our own multicast loopback
            String type = String.valueOf(obj.get("type"));
            String name = sanitize(String.valueOf(obj.get("name")));
            long now = System.currentTimeMillis();

            Peer peer = peers.computeIfAbsent(id, k -> new Peer(id, name));
            peer.name = name;
            peer.lastSeen = now;

            switch (type) {
                case "hello" -> {
                    // Reply so they see us fast.
                    if (now - lastHelloAt > 2000) {
                        lastHelloAt = now;
                        send("hello", "");
                    }
                    announce(peer.name + " is on the LAN");
                }
                case "bye" -> {
                    peers.remove(id);
                    announce(peer.name + " left the LAN");
                }
                case "msg" -> {
                    if (now < peer.mutedUntil) return; // muted
                    if (rateLimited(id, now)) return;
                    String text = sanitize(String.valueOf(obj.get("text")));
                    if (text.isBlank()) return;
                    deliverChat(peer.name, text);
                }
                default -> {}
            }
        } catch (Throwable ignored) {}
    }

    /** The plan's anti-spam: 5/sec/peer, auto-mute repeat offenders. */
    static boolean rateLimited(String id, long now) {
        long[] w = rateWindows.computeIfAbsent(id, k -> new long[]{now, 0, 0});
        if (now - w[0] > RATE_WINDOW_MS) {
            w[0] = now;
            w[1] = 0;
        }
        w[1]++;
        if (w[1] > MSG_PER_SEC) {
            w[2]++;
            if (w[2] >= 3) {
                peers.get(id).mutedUntil = now + 60_000L; // auto-mute 1 min
                announce("auto-muted a spamming LAN peer for 60s");
            }
            return true;
        }
        return false;
    }

    // ---------------- send ----------------

    /** Send a chat message to the LAN. Returns null on success. */
    public static String sendChat(String text) {
        if (!enabled) return "Whisper Net is off — /voidfall net on first.";
        String clean = sanitize(text);
        if (clean.isBlank()) return "Nothing to send.";
        if (clean.length() > 200) clean = clean.substring(0, 200);
        return send("msg", clean) ? null : "send failed";
    }

    private static boolean send(String type, String text) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            String name = mc != null && mc.player != null
                ? mc.player.getName().getString() : "player";
            var payload = new java.util.HashMap<String, String>();
            payload.put("v", "1");
            payload.put("type", type);
            payload.put("id", selfId);
            payload.put("name", name);
            payload.put("text", text);
            byte[] data = com.voidclient.config.VoidConfig.GSON.toJson(payload)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
            if (data.length > 512) return false;
            DatagramPacket pkt = new DatagramPacket(data, data.length,
                InetAddress.getByName(GROUP), PORT);
            socket.send(pkt);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void deliverChat(String from, String text) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.player != null) {
                mc.execute(() -> mc.player.sendMessage(
                    net.minecraft.text.Text.of("\u00a7d[NET] " + from + "\u00a7f: " + text), false));
            }
        } catch (Throwable ignored) {}
    }

    private static void announce(String msg) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.player != null) {
                mc.execute(() -> mc.player.sendMessage(
                    net.minecraft.text.Text.of("\u00a78[NET] \u00a77" + msg), false));
            }
        } catch (Throwable ignored) {}
    }

    /** Strip §-codes + control chars from anything that goes on the wire. */
    static String sanitize(String s) {
        if (s == null) return "";
        return s.replaceAll("\u00a7.", "").replaceAll("[\\p{Cntrl}]", "").trim();
    }

    // ---------------- queries ----------------

    public static boolean isEnabled() {
        return enabled;
    }

    public static int peerCount() {
        return peers.size();
    }

    public static String selfId() {
        return selfId;
    }

    /**
     * SILK_LACQUER Wave 1 (WIRING): live peer snapshot for the screen —
     * (name, id, seconds since lastSeen, muted) — freshest first.
     */
    public static java.util.List<PeerView> peerList() {
        long now = System.currentTimeMillis();
        var out = new java.util.ArrayList<PeerView>(peers.size());
        for (Peer p : peers.values()) {
            long idleMs = now - p.lastSeen;
            // Presence timeout: peers silent for 2 minutes drop off the list.
            if (idleMs > 120_000) {
                peers.remove(p.id);
                continue;
            }
            out.add(new PeerView(p.name, p.id, idleMs / 1000, now < p.mutedUntil));
        }
        out.sort((a, b) -> Long.compare(a.idleSeconds() * -1, b.idleSeconds() * -1) == 0
            ? a.name().compareTo(b.name())
            : Long.compare(a.idleSeconds(), b.idleSeconds()));
        return out;
    }

    /** A display-ready peer row. */
    public record PeerView(String name, String id, long idleSeconds, boolean muted) {}
}