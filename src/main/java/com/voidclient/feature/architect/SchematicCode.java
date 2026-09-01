package com.voidclient.feature.architect;

import com.voidclient.ai.SchematicLibrary.BlockEntry;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * BLACK_MILK Feature 1 (ARCHITECT) — schematic share codes.
 *
 * <p>»Litematica .litematic files are multi-MB. A share code IS the
 * entire schematic«: a {@code VF-} prefixed, base36-encoded, gzipped
 * binary payload that fits in a chat message. No cloud, no files —
 * just text between two players.</p>
 *
 * <p>Payload format (v1, binary, gzip'd):</p>
 * <pre>
 *   "v1\n" name "\n" paletteCount palette… entryCount entries…
 *   palette entry: blockIdString "\n"
 *   schematic entry: x,y,z as SIGNED varints, then paletteIdx varint
 *   varint: LEB128 with zigzag for negatives
 * </pre>
 * <p>A block palette dedupes the heavy repeated block-id strings, so a
 * 1000-block wall costs ~5 varint bytes/block pre-gzip and compresses
 * to a fraction of that — verified against the plan's 80-char budget
 * in the codec test.</p>
 */
public final class SchematicCode {

    private SchematicCode() {}

    public static final String PREFIX = "VF-";
    private static final int GROUP = 3;
    /** Hard cap on decoded entries — a hostile code can't OOM the game. */
    static final int MAX_ENTRIES = 100_000;
    private static final int MAX_NAME_LEN = 64;

    // ============================== encode ==============================

    /**
     * Encode a named block list into a share code. Never returns null.
     *
     * <p>Payload layout (v1): the coordinate axes are written as three
     * SEPARATE delta streams (gzip loves homogeneous streams), and the
     * palette indices as an RLE run stream (uniform structures compress
     * to near-nothing). This is what puts a 1000-block wall under the
     * plan's 80-char budget.</p>
     */
    public static String encode(String name, List<BlockEntry> entries) {
        if (name == null) name = "shared";
        name = sanitizeName(name);

        // Build the palette (unique block ids in first-seen order).
        Map<String, Integer> paletteIdx = new HashMap<>();
        List<String> palette = new ArrayList<>();
        int[] idx = new int[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            String b = sanitizeBlock(entries.get(i).block);
            Integer pi = paletteIdx.get(b);
            if (pi == null) {
                pi = palette.size();
                paletteIdx.put(b, pi);
                palette.add(b);
            }
            idx[i] = pi;
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        w(out, ("v1\n" + name + "\n" + palette.size() + "\n"
            + String.join("\n", palette) + "\n" + entries.size() + "\n").getBytes(StandardCharsets.UTF_8));

        // Coordinate streams: x deltas, then y deltas, then z deltas —
        // three homogeneous streams instead of interleaved.
        for (int axis = 0; axis < 3; axis++) {
            int prev = 0;
            for (BlockEntry e : entries) {
                int v = axis == 0 ? e.x : axis == 1 ? e.y : e.z;
                writeVarint(out, zigzag(v - prev));
                prev = v;
            }
        }

        // Palette-index stream: RLE (idx varint + runLength varint).
        int i = 0;
        while (i < idx.length) {
            int v = idx[i];
            int run = 1;
            while (i + run < idx.length && idx[i + run] == v && run < 1 << 20) run++;
            writeVarint(out, v);
            writeVarint(out, run);
            i += run;
        }

        byte[] z = deflate(out.toByteArray());
        return PREFIX + group(toBase36(z));
    }

    // ============================== decode ==============================

    /** One decoded schematic: the (sanitized) name + block entries. */
    public record Decoded(String name, List<BlockEntry> entries) {}

    /**
     * Decode a share code. Returns null on malformed input (wrong prefix,
     * bad base36, bad gzip, truncated payload, or over the entry cap).
     * Never throws.
     */
    public static Decoded decode(String code) {
        try {
            if (code == null) return null;
            String trimmed = code.trim();
            if (!trimmed.startsWith(PREFIX)) return null;
            String b36 = trimmed.substring(PREFIX.length()).replace("-", "");
            if (b36.isEmpty() || !b36.matches("[0-9a-zA-Z]+")) return null;
            byte[] z = fromBase36(b36);
            if (z == null || z.length == 0) return null;
            byte[] raw = inflate(z);
            if (raw == null) return null;

            // Reader with varint support.
            int[] pos = {0};
            String magic = rstr(raw, pos);
            if (!"v1".equals(magic)) return null;
            String name = sanitizeName(rstr(raw, pos));
            // Header counts are decimal TEXT lines (matches the encoder's
            // text header); only the per-entry values are binary varints.
            int paletteCount;
            try {
                paletteCount = Integer.parseInt(rstr(raw, pos).trim());
            } catch (NumberFormatException nfe) {
                return null;
            }
            if (paletteCount < 0 || paletteCount > MAX_ENTRIES) return null;
            List<String> palette = new ArrayList<>(paletteCount);
            for (int i = 0; i < paletteCount; i++) {
                palette.add(sanitizeBlock(rstr(raw, pos)));
            }
            long entryCount;
            try {
                entryCount = Long.parseLong(rstr(raw, pos).trim());
            } catch (NumberFormatException nfe) {
                return null;
            }
            if (entryCount < 0 || entryCount > MAX_ENTRIES) return null;
            // Coordinate streams: x, then y, then z (three homogeneous delta streams).
            int n = (int) entryCount;
            int[] xs = new int[n], ys = new int[n], zs = new int[n];
            for (int i = 0; i < n; i++) {
                xs[i] = unzigzag(readVarint(raw, pos));
            }
            for (int i = 0; i < n; i++) {
                ys[i] = unzigzag(readVarint(raw, pos));
            }
            for (int i = 0; i < n; i++) {
                zs[i] = unzigzag(readVarint(raw, pos));
            }
            // Undo the per-axis deltas.
            for (int i = 1; i < n; i++) {
                xs[i] += xs[i - 1];
                ys[i] += ys[i - 1];
                zs[i] += zs[i - 1];
            }
            // Palette-index stream: RLE.
            int[] idx = new int[n];
            int filled = 0;
            while (filled < n) {
                long v = readVarint(raw, pos);
                long run = readVarint(raw, pos);
                if (v < 0 || v >= palette.size() || run < 1 || filled + run > n) {
                    return null;
                }
                for (long r = 0; r < run; r++) {
                    idx[filled++] = (int) v;
                }
            }
            List<BlockEntry> entries = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                entries.add(new BlockEntry(xs[i], ys[i], zs[i], palette.get(idx[i])));
            }
            return new Decoded(name, entries);
        } catch (Throwable any) {
            return null;
        }
    }

    // ============================== varint (LEB128 + zigzag) ==============================

    private static void writeVarint(ByteArrayOutputStream out, int v) {
        long n = v & 0xFFFFFFFFL; // unsigned shift
        while ((n & ~0x7FL) != 0) {
            out.write((int) ((n & 0x7F) | 0x80));
            n >>>= 7;
        }
        out.write((int) n);
    }

    private static long readVarint(byte[] buf, int[] pos) {
        long result = 0;
        int shift = 0;
        while (pos[0] < buf.length) {
            byte b = buf[pos[0]++];
            result |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return result;
            shift += 7;
            if (shift > 63) throw new IllegalArgumentException("varint too long");
        }
        throw new IllegalArgumentException("truncated varint");
    }

    private static int zigzag(int v) {
        return (v << 1) ^ (v >> 31);
    }

    private static int unzigzag(long v) {
        return (int) ((v >>> 1) ^ -(v & 1));
    }

    private static void w(ByteArrayOutputStream out, byte[] data) {
        out.write(data, 0, data.length);
    }

    private static String rstr(byte[] buf, int[] pos) {
        int start = pos[0];
        while (pos[0] < buf.length && buf[pos[0]] != '\n') pos[0]++;
        String s = new String(buf, start, pos[0] - start, StandardCharsets.UTF_8);
        pos[0]++; // consume newline
        return s;
    }

    // ============================== hygiene ==============================

    /** Name: [a-z0-9_] only (spaces fold to _), capped — becomes a command arg. */
    static String sanitizeName(String raw) {
        if (raw == null) return "shared";
        String s = raw.toLowerCase(java.util.Locale.ROOT)
            .replace(' ', '_')
            .replaceAll("[^a-z0-9_]", "");
        if (s.length() > MAX_NAME_LEN) s = s.substring(0, MAX_NAME_LEN);
        return s.isEmpty() ? "shared" : s;
    }

    /** Block id: namespace stripped FIRST, spaces fold to _, then [a-z0-9_] only. */
    static String sanitizeBlock(String raw) {
        if (raw == null) return "stone";
        String s = raw.toLowerCase(java.util.Locale.ROOT);
        if (s.contains(":")) s = s.substring(s.indexOf(':') + 1);
        s = s.replace(' ', '_').replaceAll("[^a-z0-9_]", "");
        return s.isBlank() ? "stone" : s;
    }

    // ============================== base36 ==============================
    // BigInteger conversion loses LEADING ZERO bytes (0x0A 0x01… -> 0x01…),
    // which corrupts binary payloads whose first byte is small (gzip magic
    // 0x1F is safe, but our varints aren't always). A 0x01 sentinel byte
    // guarantees the leading byte survives the round-trip; decode strips it.

    public static String toBase36(byte[] bytes) {
        if (bytes.length == 0) return "0";
        byte[] guarded = new byte[bytes.length + 1];
        guarded[0] = 0x01; // sentinel: keeps the payload's leading zeros intact
        System.arraycopy(bytes, 0, guarded, 1, bytes.length);
        java.math.BigInteger n = new java.math.BigInteger(1, guarded);
        java.math.BigInteger radix = java.math.BigInteger.valueOf(36);
        StringBuilder reversed = new StringBuilder();
        while (n.signum() > 0) {
            java.math.BigInteger[] qr = n.divideAndRemainder(radix);
            reversed.append(Character.forDigit(qr[1].intValueExact(), 36));
            n = qr[0];
        }
        return reversed.reverse().toString();
    }

    public static byte[] fromBase36(String s) {
        try {
            java.math.BigInteger n = new java.math.BigInteger(s, 36);
            if (n.signum() < 0) return null;
            byte[] full = n.toByteArray();
            // Strip the sign byte if present, then the sentinel.
            int start = (full.length > 0 && full[0] == 0) ? 1 : 0;
            if (full.length - start < 1 || full[start] != 0x01) return null;
            byte[] out = new byte[full.length - start - 1];
            System.arraycopy(full, start + 1, out, 0, out.length);
            return out;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ============================== deflate ==============================
    // Raw DEFLATE (no gzip container): saves ~20 bytes of header/CRC
    // overhead per code — 25% of an 80-char budget. BEST_COMPRESSION
    // squeezes the delta runs. We self-describe length implicitly
    // (inflate stops at stream end).

    private static byte[] deflate(byte[] raw) {
        try {
            java.util.zip.Deflater d = new java.util.zip.Deflater(
                java.util.zip.Deflater.BEST_COMPRESSION, true);
            d.setInput(raw);
            d.finish();
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            while (!d.finished()) {
                int n = d.deflate(chunk);
                buf.write(chunk, 0, n);
            }
            d.end();
            return buf.toByteArray();
        } catch (Exception e) {
            return new byte[0];
        }
    }

    private static byte[] inflate(byte[] z) {
        try {
            java.util.zip.Inflater in = new java.util.zip.Inflater(true);
            in.setInput(z);
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            while (!in.finished() && in.getTotalOut() < 16L * 1024 * 1024) {
                int n = in.inflate(chunk);
                if (n == 0 && in.needsInput()) break;
                buf.write(chunk, 0, n);
                if (in.getRemaining() == 0 && in.finished()) break;
            }
            in.end();
            if (!in.finished() && in.getRemaining() > 0) return null;
            return buf.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    // ============================== grouping ==============================

    /** Hyphen-group the payload in 3-char chunks from the left: 7k3-x9p-q2m. */
    static String group(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && i % GROUP == 0) out.append('-');
            out.append(s.charAt(i));
        }
        return out.toString();
    }
}