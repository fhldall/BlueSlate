package io.github.fhldall.blueslate;

final class Gestures {
    static final int GAP = 8;
    float startX, centerY;
    boolean scroll, pinch;
    private boolean switched;
    private float spanAnchor;

    private long lastInput, nextReport, lastFrame;
    private double balance, distance;
    float velocity;
    private boolean gliding;

    static float factor(int value, int neutral, int max, int range) {
        int width = value < neutral ? neutral : max - neutral;
        return (float) Math.pow(range, (value - neutral) / (double) width);
    }

    void begin(float x, float y, float span, long time) {
        startX = x;
        centerY = y;
        spanAnchor = span;
        switched = pinch = scroll = gliding = false;
        lastInput = nextReport = lastFrame = time;
        distance = balance = velocity = 0;
    }

    int window(float x) {
        if (switched || Math.abs(x - startX) < 56) return 0;
        switched = true;
        return x > startX ? 1 : -1;
    }

    int zoom(float y, float span, boolean enabled) {
        return zoom(startX, y, span, enabled);
    }

    int zoom(float x, float y, float span, boolean enabled) {
        if (scroll) return 0;
        float stretch = span - spanAnchor;
        if (!pinch) {
            double drift = Math.hypot(x - startX, y - centerY);
            if (enabled && Math.abs(stretch) >= 12 && Math.abs(stretch) > drift * 1.5)
                pinch = true;
            else if (drift >= 5) scroll = true;
        }
        if (!pinch || !enabled || Math.abs(stretch) < 12) return 0;
        spanAnchor = span;
        return stretch > 0 ? 1 : -1;
    }

    static final class Axes {
        private static final int X = 1, Y = 2, BOTH = 3;
        int mode;
        boolean decided;
        float x, y;

        void reset() {
            x = y = mode = 0;
            decided = false;
        }

        void accept(float dx, float dy, float totalX, float totalY) {
            float ax = Math.abs(totalX), ay = Math.abs(totalY);
            if (!decided && Math.max(ax, ay) >= 5) {
                mode = ax >= 2 * ay ? X : ay >= 2 * ax ? Y : BOTH;
                decided = true;
            }
            // On unlocking, restore the displacement suppressed on that axis.
            if (mode == X && ay >= 16) {
                mode = BOTH;
                dy = totalY;
            } else if (mode == Y && ax >= 16) {
                mode = BOTH;
                dx = totalX;
            }
            x = (mode & X) != 0 ? dx : 0;
            y = (mode & Y) != 0 ? dy : 0;
        }
    }

    // Dragging a scrollbar moves the viewport. Two fingers move the content.
    static float scrollRate(float speed, boolean rail, boolean reverseFingers) {
        return rail || reverseFingers ? -speed : speed;
    }

    static double compression(double amount) {
        return amount <= 100 ? 1 : Math.sqrt(100 / amount);
    }

    int wheel(float delta, long time, float rate) {
        if (delta == 0) return drain(time);
        gliding = false;
        // The signed rate selects the scroll direction before accumulating inertia.
        double ticks = delta * rate;
        if (ticks * velocity < 0 || ticks * balance < 0) {
            distance = balance = 0;
            velocity = 0;
        }
        long dt = Math.max(1, time - lastInput);
        lastInput = time;
        distance += Math.abs(delta);
        ticks *= compression(100 * Math.abs(ticks));
        balance += ticks;
        velocity = (float) (ticks / dt);
        return drain(time);
    }

    private int drain(long time) {
        if (time < nextReport || Math.abs(balance) < 1) return 0;
        int count = Math.abs(balance) >= 4 ? 2 : 1;
        if (balance < 0) count = -count;
        balance -= count;
        nextReport = time + GAP;
        return count;
    }

    boolean fling(long time) {
        lastFrame = time;
        gliding = time - lastInput <= 40 && distance >= 16 && Math.abs(velocity) >= 0.04;
        return gliding;
    }

    boolean pending() {
        return gliding || Math.abs(balance) >= 1;
    }

    private static final double DECAY = 44;
    private static final double BRAKE = 1.0 / 5500;

    static double travel(double ms, double speed) {
        if (Math.abs(speed) >= 0.1)
            return speed * DECAY * -Math.expm1(-ms / DECAY);
        double duration = Math.min(ms, Math.abs(speed) / BRAKE);
        return Math.copySign(duration * (Math.abs(speed) - duration * BRAKE / 2), speed);
    }

    int coast(long time) {
        if (gliding && time > lastFrame) {
            double ms = time - lastFrame;
            lastFrame = time;
            balance += travel(ms, velocity);
            double speed = Math.abs(velocity);
            speed = speed >= 0.1 ? speed * Math.exp(-ms / DECAY) : speed - ms * BRAKE;
            gliding = speed >= 0.005;
            velocity = gliding ? (float) Math.copySign(speed, velocity) : 0;
        }
        return drain(time);
    }
}
