package com.yingjian.feiyi.feature.waterfall;

/** One input sample per camera frame or touch tick. Positions are mirrored screen fractions. */
final class CurtainStory {
    enum Act { EXPLORE, PART, BECKON, FINALE }
    // tilt is the sideways lean of the palm, mirrored into screen space.
    record Finger(float x, float y, boolean extended, float tilt) {
        Finger(float x, float y, boolean extended) { this(x,y,extended,0); }
    }

    static final float LIGHT_X = .60f, LIGHT_Y = .49f;

    Act act = Act.EXPLORE;
    boolean joined, lowered;
    float opening, progress;
    long changedAt;
    private long since = -1, previous = -1;

    void reset() {
        restore(Act.EXPLORE, 0);
    }

    void restore(Act next, long now) {
        act = next;
        opening = next.ordinal() >= Act.BECKON.ordinal() ? 1 : 0;
        joined = lowered = false;
        changedAt = now;
        interrupt();
    }

    // Do not count a missing frame, a pause or a change of input mode as a held gesture.
    void interrupt() {
        since = previous = -1;
        progress = 0;
    }

    void accept(Finger a, Finger b, long now) {
        if (act == Act.FINALE) return;
        if (a == null) {
            interrupt();
            return;
        }
        if (now - previous > 260) interrupt();
        previous = now;
        switch (act) {
            case EXPLORE -> {
                boolean near = atFalls(a) || atFalls(b);
                if (hold(near, now, 450)) restore(Act.PART, now);
            }
            case PART -> {
                float gap = b == null ? 0 : Math.abs(b.x - a.x);
                boolean level = b != null && Math.abs(b.y - a.y) < .38f;
                if (!joined) {
                    if (hold(level && gap <= .36f, now, 180)) {
                        joined = true;
                        interrupt();
                    }
                } else {
                    if (level) opening = unit((gap - .28f) / .29f);
                    if (hold(level && gap >= .56f, now, 270)) restore(Act.BECKON, now);
                }
            }
            case BECKON -> {
                // Both hands must start below the raised zone to avoid an accidental curtain call.
                float highest = b == null ? a.y : Math.min(a.y, b.y);
                if (!lowered) {
                    if (hold(highest >= .43f, now, 160)) {
                        lowered = true;
                        interrupt();
                    }
                } else if (hold(highest <= .30f, now, 330)) {
                    restore(Act.FINALE, now);
                }
            }
            case FINALE -> { }
        }
    }

    static boolean atFalls(Finger f) {
        if (f == null || !f.extended) return false;
        return Math.hypot((f.x - LIGHT_X)/.085f, (f.y - LIGHT_Y)/.16f) <= 1;
    }

    private boolean hold(boolean matches, long time, long duration) {
        if (!matches) {
            since = -1;
            progress = 0;
        } else {
            if (since < 0) since = time;
            progress = unit((time - since) / (float) duration);
        }
        return progress >= 1;
    }

    static float unit(float v) {
        return Math.max(0, Math.min(1, v));
    }
}
