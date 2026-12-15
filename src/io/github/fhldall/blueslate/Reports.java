package io.github.fhldall.blueslate;

import java.util.Arrays;

/** Only prefix() includes an ID in the returned packet. */
final class Reports {
    static final int KEY = 1, MOUSE = 2, MEDIA = 3;
    static final byte[] MAP = composite(false);
    static final byte[] COMPACT = composite(true);
    static final byte[] POINTER = hex(pointer(false));

    private Reports() {}

    private static byte[] composite(boolean compact) {
        String keyboard =
                "05 01 09 06 A1 01 85 01 " +
                "05 07 19 E0 29 E7 15 00 25 01 75 01 95 08 81 02 " + // modifiers
                "75 08 95 01 81 01 " + // reserved
                "19 00 " + (compact ? "2A FF 00 26 FF 00 95 05 " : "29 65 25 65 95 06 ") + "81 00 ";
        if (!compact) {
            keyboard += "05 08 19 01 29 05 25 01 75 01 95 05 91 02 95 03 91 01 ";
        }
        String consumer = "05 0C 09 01 A1 01 85 03 " +
                "15 00 26 FF 03 19 00 2A FF 03 75 10 95 01 81 00 C0";
        return hex(keyboard + "C0 " + pointer(true) + consumer);
    }

    private static String pointer(boolean extended) {
        return "05 01 09 02 A1 01 " + (extended ? "85 02 " : "") +
                "09 01 A1 00 05 09 15 00 25 01 75 01 19 01 " +
                (extended ? "29 05 95 05 81 02 95 03 " : "29 03 95 03 81 02 95 05 ") +
                "81 01 " + // pad buttons to a byte
                "05 01 09 30 09 31 09 38 15 81 25 7F 75 08 95 03 81 06 " +
                (extended ? "05 0C 0A 38 02 95 01 81 06 " : "") + // AC Pan
                "C0 C0 ";
    }

    static byte[] hex(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return new byte[0];
        String[] fields = trimmed.split("\\s+");
        byte[] result = new byte[fields.length];
        for (int i = 0; i < fields.length; i++) result[i] = (byte) Integer.parseInt(fields[i], 16);
        return result;
    }

    static byte[] classicPayload(int id, byte[] data, boolean compact) {
        return compact && id == KEY && data.length == 8 ? Arrays.copyOf(data, 7) : data;
    }

    static int clamp(int value) {
        return Math.max(-127, Math.min(127, value));
    }

    static byte[] mouse(int buttons, int x, int y, int wheel) {
        return new byte[] {(byte) (buttons & 31), (byte) clamp(x), (byte) clamp(y),
                (byte) clamp(wheel), 0};
    }

    static boolean combineMotion(byte[] pending, byte[] next) {
        int length = pending.length;
        if ((length != 4 && length != 5) || length != next.length || pending[0] != next[0]) {
            return false;
        }
        boolean moving = false, incoming = false;
        for (int i = 1; i < length; i++) {
            moving |= pending[i] != 0;
            incoming |= next[i] != 0;
            int sum = pending[i] + next[i];
            if (sum < -127 || sum > 127) return false;
        }
        if (!moving || !incoming) return false;
        // A rejected packet must remain intact, even when only the last axis overflows.
        for (int i = 1; i < length; i++) pending[i] += next[i];
        return true;
    }

    static byte[] prefix(int id, byte[] payload) {
        byte[] packet = new byte[payload.length + 1];
        packet[0] = (byte) id;
        System.arraycopy(payload, 0, packet, 1, payload.length);
        return packet;
    }

    static byte[] media(int usage) {
        return new byte[] {(byte) usage, (byte) (usage >>> 8)};
    }

    static byte[] key(int mods, int code) {
        return new byte[] {(byte) mods, 0, (byte) code, 0, 0, 0, 0, 0};
    }

    static byte[] chord(int mods, int[] codes) {
        if (codes.length > 6) throw new IllegalArgumentException("At most six ordinary keys");
        byte[] report = key(mods, 0);
        for (int i = 0; i < codes.length; i++) report[i + 2] = (byte) codes[i];
        return report;
    }
}
