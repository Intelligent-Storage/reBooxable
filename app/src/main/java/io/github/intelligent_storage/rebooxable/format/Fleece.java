package io.github.intelligent_storage.rebooxable.format;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only decoder for Fleece, the binary JSON format Couchbase Lite uses for
 * document bodies. BOOX keeps its notes and library databases in Couchbase Lite.
 *
 * Ported from the MIT-licensed obsidian-boox-cloud-sync plugin (src/fleece.ts)
 * by Ahmed Mrabet. Format reference:
 * https://github.com/couchbaselabs/fleece/blob/master/Fleece.md
 *
 * Values come back as: Map (dict), List (array), String, byte[] (binary),
 * Long, Double, Boolean, or null.
 */
public final class Fleece {
    private Fleece() {}

    public static final class FleeceException extends RuntimeException {
        public FleeceException(String message) { super(message); }
    }

    public static Object decode(byte[] data) { return decode(data, Collections.emptyList()); }

    public static Object decode(byte[] data, List<String> sharedKeys) {
        if (data == null || data.length < 2) throw new FleeceException("Fleece data is too short.");
        Decoder decoder = new Decoder(data, sharedKeys);
        return decoder.value(decoder.target(data.length - 2, false), 0);
    }

    private static final class Decoder {
        final byte[] d;
        final List<String> shared;

        Decoder(byte[] d, List<String> shared) { this.d = d; this.shared = shared; }

        int u8(int pos) {
            if (pos < 0 || pos >= d.length) throw new FleeceException("Fleece value out of range.");
            return d[pos] & 0xff;
        }

        long u16be(int pos) { return ((long) u8(pos) << 8) | u8(pos + 1); }

        long u32be(int pos) { return ((long) u8(pos) << 24) | ((long) u8(pos + 1) << 16) | ((long) u8(pos + 2) << 8) | u8(pos + 3); }

        /** Returns {value, nextPos}. */
        long[] varint(int pos) {
            long value = 0;
            int shift = 0;
            while (true) {
                if (pos >= d.length || shift > 35) throw new FleeceException("Invalid Fleece varint.");
                int b = d[pos++] & 0xff;
                value += (long) (b & 0x7f) << shift;
                shift += 7;
                if (b < 0x80) return new long[]{value, pos};
            }
        }

        /** Resolves a slot that may hold a pointer (high bit set) to the position it targets. */
        int target(int pos, boolean wide) {
            if ((u8(pos) & 0x80) == 0) return pos;
            long offset;
            if (wide) {
                long raw = u32be(pos);
                if ((raw & 0x40000000L) != 0) throw new FleeceException("External Fleece pointers are not supported.");
                offset = (raw & 0x3fffffffL) * 2;
            } else {
                offset = (u16be(pos) & 0x7fff) * 2;
            }
            if (offset == 0 || offset > pos) throw new FleeceException("Invalid Fleece pointer.");
            int next = (int) (pos - offset);
            // A pointer reached through a pointer is always wide.
            return (u8(next) & 0x80) != 0 ? target(next, true) : next;
        }

        Object value(int pos, int depth) {
            if (depth > 64) throw new FleeceException("Fleece data is nested too deeply.");
            int first = u8(pos);
            int tag = first >> 4, low = first & 0x0f;
            switch (tag) {
                case 0: {
                    int v = (low << 8) | u8(pos + 1);
                    return (long) ((v & 0x800) != 0 ? v - 0x1000 : v);
                }
                case 1: {
                    int size = (low & 7) + 1;
                    long v = 0;
                    for (int i = size - 1; i >= 0; i--) v = (v << 8) | u8(pos + 1 + i);
                    boolean unsigned = (low & 8) != 0;
                    if (!unsigned && size < 8 && (v & (1L << (size * 8 - 1))) != 0) v -= 1L << (size * 8);
                    return v;
                }
                case 2: {
                    ByteBuffer bb = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
                    if ((low & 8) != 0) { u8(pos + 9); return bb.getDouble(pos + 2); }
                    u8(pos + 5);
                    return (double) bb.getFloat(pos + 2);
                }
                case 3:
                    if ((low & 0x8) != 0) return (low & 0x4) != 0 ? null : Boolean.TRUE;
                    return (low & 0x4) != 0 ? Boolean.FALSE : null;
                case 4:
                case 5: {
                    long size = low;
                    int start = pos + 1;
                    if (size == 0x0f) { long[] r = varint(start); size = r[0]; start = (int) r[1]; }
                    if (start + size > d.length) throw new FleeceException("Fleece string out of range.");
                    byte[] bytes = new byte[(int) size];
                    System.arraycopy(d, start, bytes, 0, (int) size);
                    return tag == 4 ? new String(bytes, StandardCharsets.UTF_8) : bytes;
                }
                case 6:
                case 7: {
                    boolean wide = (low & 8) != 0;
                    int width = wide ? 4 : 2;
                    long count = ((low & 7) << 8) | u8(pos + 1);
                    int start = pos + 2;
                    if (count == 0x7ff) {
                        long[] r = varint(start);
                        count = r[0];
                        start = (int) r[1];
                        start += start & 1;
                    }
                    if (tag == 6) {
                        List<Object> out = new ArrayList<>();
                        for (int i = 0; i < count; i++) out.add(value(target(start + i * width, wide), depth + 1));
                        return out;
                    }
                    Map<String, Object> out = new LinkedHashMap<>();
                    for (int i = 0; i < count; i++) {
                        Object key = value(target(start + 2 * i * width, wide), depth + 1);
                        String name;
                        if (key instanceof Long) {
                            int idx = (int) (long) (Long) key;
                            name = idx >= 0 && idx < shared.size() ? shared.get(idx) : null;
                        } else if (key instanceof String) {
                            name = (String) key;
                        } else {
                            name = null;
                        }
                        if (name == null) throw new FleeceException("Unknown Fleece shared key.");
                        out.put(name, value(target(start + (2 * i + 1) * width, wide), depth + 1));
                    }
                    return out;
                }
                default:
                    return value(target(pos, false), depth + 1);
            }
        }
    }
}
