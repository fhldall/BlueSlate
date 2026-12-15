package io.github.fhldall.blueslate;

import java.util.ArrayDeque;

public final class StrokeQueue {
    private final ArrayDeque<Frame> frames = new ArrayDeque<>();

    public void tap(int code, long now) {
        frames.addLast(new Frame(now, code, false, null));
    }

    public void state(byte[] data, long now) {
        frames.addLast(new Frame(now, 0, false, data.clone()));
    }

    public boolean isEmpty() {
        return frames.isEmpty();
    }

    public void clear() {
        frames.clear();
    }

    public Frame remove() {
        Frame next = frames.removeFirst();
        // Expand a tap only when its press is taken, keeping the release adjacent.
        if (next.text && !next.up) {
            frames.addFirst(new Frame(next.queued, next.code, true, null));
        }
        return next;
    }

    public static int interval(boolean ble, boolean careful) {
        if (careful) return 50;
        return ble ? 0 : 22;
    }

    public static final class Frame {
        public final long queued;
        public final boolean text;
        public final boolean up;
        private final int code;
        private final byte[] snapshot;

        private Frame(long queued, int code, boolean up, byte[] snapshot) {
            this.queued = queued;
            this.text = snapshot == null;
            this.up = up;
            this.code = code;
            this.snapshot = snapshot;
        }

        public byte[] report(int held) {
            if (!text) return snapshot;
            if (up) return Reports.key(held, 0);
            return Reports.key((code >>> 8) & 0xff, code & 0xff);
        }
    }
}
