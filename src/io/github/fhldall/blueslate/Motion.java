package io.github.fhldall.blueslate;

/** One contact sequence, with positions in dp and times in milliseconds. */
final class Motion {
    interface Output {
        void emit(int dx, int dy, int wheel);
    }

    private final Output output;
    float x, y;
    int peak;
    boolean tap, second, dragging;
    private float originX, originY, clickX, clickY;
    private long pressed, sampled, clicked;
    private boolean hasClick;
    private double carryX, carryY, carryWheel;

    Motion(Output output) {
        this.output = output;
    }

    void reset() {
        peak = 0;
        hasClick = tap = second = dragging = false;
        carryX = carryY = carryWheel = 0;
    }

    void down(float sx, float sy, long time, boolean allowTap) {
        second = allowTap && hasClick && time >= clicked && time - clicked <= 300
                && Math.hypot(sx - clickX, sy - clickY) <= 28;
        hasClick = dragging = false;
        tap = allowTap;
        pressed = sampled = time;
        originX = x = sx;
        originY = y = sy;
        peak = 1;
        carryX = carryY = carryWheel = 0;
    }

    void fingers(int count, float sx, float sy) {
        peak = Math.max(peak, count);
        second = false;
        if (peak > 2) tap = false;
        originX = x = sx;
        originY = y = sy;
    }

    private boolean moved(float sx, float sy) {
        return Math.hypot(sx - originX, sy - originY) > 5;
    }

    void move(int count, float sx, float sy, float speed, long time, boolean accelerate) {
        if (peak != count || count > 2 || (dragging && count != 1)) return;
        float dx = sx - x, dy = sy - y;
        long elapsed = Math.max(1, time - sampled);
        sampled = time;
        x = sx;
        y = sy;
        if (moved(x, y)) tap = false;
        if (count == 2) {
            if (dy * carryWheel > 0) carryWheel = 0;
            carryWheel -= dy / 15.0;
            int ticks = (int) carryWheel;
            carryWheel -= ticks;
            if (ticks != 0) output.emit(0, 0, ticks);
            return;
        }

        boolean startDrag = second && !dragging && !tap;
        dragging |= startDrag;
        double gain = speed;
        if (accelerate) {
            double velocity = Math.hypot(dx, dy) / elapsed;
            gain *= 0.55 + 1.65 * velocity / (velocity + 0.8);
        }
        // Keep subpixel travel until the next sample on the same heading.
        if (dx * carryX < 0) carryX = 0;
        if (dy * carryY < 0) carryY = 0;
        carryX += gain * dx;
        carryY += gain * dy;
        int ix = (int) carryX, iy = (int) carryY;
        carryX -= ix;
        carryY -= iy;
        if (startDrag || ix != 0 || iy != 0) output.emit(ix, iy, 0);
    }

    int up(float sx, float sy, long time) {
        // Pad releases a latched drag after reading the button result.
        if (!tap || dragging || time - pressed > 260) return 0;
        if (peak == 2) return 2;
        if (peak != 1 || moved(sx, sy)) return 0;
        hasClick = true;
        clicked = time;
        clickX = sx;
        clickY = sy;
        return 1;
    }
}
