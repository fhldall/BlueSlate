package io.github.fhldall.blueslate;

import java.util.Arrays;
import static io.github.fhldall.blueslate.Reports.*;

public final class DescriptorTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    private static void bytes(byte[] actual, String expected) {
        if (!Arrays.equals(actual, hex(expected))) throw new AssertionError(Arrays.toString(actual));
    }

    // Decode short items and measure payload bits independently of report generation.
    private static void inspect(byte[] map, int keys) {
        int id = 0, size = 0, count = 0, depth = 0, page = 0, usage = 0, max = 0;
        int[] in = new int[4], out = new int[4];
        boolean pan = false;
        for (int i = 0; i < map.length;) {
            int header = map[i++] & 255;
            int n = header & 3;
            if (n == 3) n = 4;
            int value = 0;
            for (int j = 0; j < n; j++) value |= (map[i++] & 255) << (8 * j);
            switch (header & 252) {
                case 0x04: page = value; break;
                case 0x08: usage = value; break;
                case 0x24: max = value; break;
                case 0x74: size = value; break;
                case 0x84: check(keys != 0 && value > 0 && value <= 3); id = value; break;
                case 0x94: count = value; break;
                case 0xA0: depth++; break;
                case 0xC0: depth--; check(depth >= 0); break;
                case 0x90: check(page == 8); out[id] += count * size; break;
                case 0x80:
                    if (id == 1 && value == 0) check(page == 7 && max == (keys == 5 ? 255 : 101) && count == keys && size == 8);
                    if (id == 3) check(page == 12 && max == 1023 && size == 16 && value == 0);
                    if (page == 9 && value == 2) check(size == 1 && count == (keys == 0 ? 3 : 5));
                    if (page == 1 && value == 6) check(usage == 0x38 && size == 8 && count == 3);
                    if (page == 12 && value == 6) {
                        check(id == 2 && usage == 0x238 && size == 8 && count == 1);
                        pan = true;
                    }
                    in[id] += count * size;
                    break;
            }
        }
        check(depth == 0 && pan == (keys != 0));
        check(Arrays.equals(in, keys == 0 ? new int[]{32,0,0,0} : new int[]{0,16+8*keys,40,16}));
        check(Arrays.equals(out, new int[]{0,keys == 6 ? 8 : 0,0,0}));
    }

    public static void main(String[] args) {
        inspect(MAP, 6);
        inspect(COMPACT, 5);
        inspect(POINTER, 0);
        bytes(key(128, 255), "80 00 FF 00 00 00 00 00");
        byte[] full = chord(3, new int[]{4,5,6,7,8,9});
        bytes(classicPayload(KEY, full, true), "03 00 04 05 06 07 08");
        bytes(classicPayload(KEY, full, false), "03 00 04 05 06 07 08 09");
        bytes(classicPayload(MOUSE, full, true), "03 00 04 05 06 07 08 09");
        bytes(prefix(MEDIA, media(1023)), "03 FF 03");
        try {
            chord(0, new int[7]);
            throw new AssertionError("seven keys accepted");
        } catch (IllegalArgumentException expected) {
            // Six slots are available.
        }
        bytes(mouse(31, -128, 300, -1), "1F 81 7F FF 00");
        byte[] p = hex("01 01 00 00 7E");
        check(!combineMotion(p, hex("01 02 00 00 02")));
        bytes(p, "01 01 00 00 7E");
        check(!combineMotion(p, hex("02 01 00 00 00")));
        check(!combineMotion(p, hex("01 01 00 00")));
        byte[] still = mouse(1,0,0,0);
        check(!combineMotion(p, still) && !combineMotion(still, p));
        check(combineMotion(p, hex("01 FF 81 00 01")));
        bytes(p, "01 00 81 00 7F");
        check(!combineMotion(p, hex("01 00 FF 00 00")));
        byte[] plain = hex("00 01 FF 00");
        check(combineMotion(plain, hex("00 01 01 FF")));
        bytes(plain, "00 02 00 FF");
        System.out.println("DescriptorTest passed");
    }
}
