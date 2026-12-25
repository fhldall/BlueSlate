package io.github.fhldall.blueslate;

/** Clipboard text reduced to what a US HID keyboard can type. */
final class Paste {
    static final int MAX = 10000;
    private static final int SAMPLE = 8;
    final String text, sample;
    final int replaced, skipped;

    Paste(String raw) {
        StringBuilder out = new StringBuilder(), missing = new StringBuilder();
        int swaps = 0, lost = 0, shown = 0;
        raw = raw.replace("\r\n", "\n").replace('\r', '\n');
        for (int i = 0; i < raw.length(); ) {
            int c = raw.codePointAt(i);
            i += Character.charCount(c);
            // Backspace and Esc have key codes, but would edit or close things on the host.
            boolean control = c < ' ' && c != '\n' && c != '\t';
            if (!control && c < 127 && Typing.stroke((char) c) >= 0) {
                out.append((char) c);
                continue;
            }
            String ascii = ascii(c);
            if (ascii != null) {
                out.append(ascii);
                swaps++;
                continue;
            }
            lost++;
            if (!control && c != 127 && shown < SAMPLE && missing.indexOf(new String(Character.toChars(c))) < 0) {
                missing.appendCodePoint(c);
                shown++;
            }
        }
        text = out.toString();
        sample = missing.toString();
        replaced = swaps;
        skipped = lost;
    }

    private static String ascii(int c) {
        switch (c) {
            case 0x2018: case 0x2019: return "'";
            case 0x201c: case 0x201d: return "\"";
            case 0x2010: case 0x2011: case 0x2013: case 0x2014: case 0x2212: return "-";
            case 0x2026: return "...";
            case 0xa0: case 0x202f: case 0x3000: return " ";
            case 0x200b: case 0xfeff: return "";
            default: return null;
        }
    }

    // Each character is a press and a release report.
    static int seconds(int length, int interval) {
        return (int) (length * 2L * interval / 1000);
    }

    static String duration(int seconds, boolean english) {
        if (seconds < 60) return seconds + (english ? " s" : " 秒");
        return (seconds + 30) / 60 + (english ? " min" : " 分钟");
    }
}
