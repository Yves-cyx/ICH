package com.yingjian.feiyi.ui;

import com.yingjian.feiyi.data.Models.Work;

/** Stage poses are temporary. Never lend the editor's mutable model to a performance. */
final class LanternPlay {
    enum Action { BOW, STEP, SALUTE }
    Work actor;
    boolean flipped, pair;
    float lift;
    int backdrop;
    boolean lit;
    private Action action;
    private float x, y, angle;

    LanternPlay() { reset(); }

    void reset() {
        actor = new Work();
        actor.shape = "warrior";
        actor.palette = "cinnabar";
        actor.x = .32f;
        flipped = false;
        pair = lit = true;
        lift = 0;
        backdrop = 0;
        action = null;
    }

    void take(Work work) {
        stop();
        actor = work.copy();
        flipped = false;
        pair = false;
    }

    void move(float x, float y) {
        actor.x = clamp(x, .08f, .92f);
        actor.y = clamp(y, .22f, .78f);
    }

    void flip() {
        stop();
        flipped = !flipped;
    }

    void begin(Action next) {
        stop();
        action = next;
        x = actor.x;
        y = actor.y;
        angle = actor.angle;
    }

    void frame(float fraction) {
        if (action == null) return;
        float t = clamp(fraction, 0, 1);
        float pulse = (float) Math.sin(Math.PI * t);
        float facing = flipped ? -1f : 1f;
        switch (action) {
            case BOW -> {
                lift = .47f * pulse;
                actor.angle = angle + 19f * facing * pulse * pulse;
                actor.y = y + .026f * pulse;
            }
            case STEP -> {
                // The hand rod travels in two short arcs. Keep the travelled distance on release.
                float stride = t * t * (3 - 2 * t);
                float bounce = (float) Math.sin(Math.PI * 2 * stride);
                actor.x = clamp(x + facing * .24f * stride, .08f, .92f);
                actor.y = y - .067f * Math.abs(bounce);
                lift = .33f * Math.abs(bounce);
                actor.angle = angle + 4 * facing * bounce;
            }
            case SALUTE -> {
                lift = Math.min(1, 1.15f * pulse);
                actor.y = y - .038f * pulse;
                actor.angle = angle - facing * 9f * pulse;
            }
        }
        if (t >= 1) stop();
    }

    void stop() {
        if (action != null) {
            actor.angle = angle;
            actor.y = y;
            lift = 0;
            action = null;
        }
    }

    private static float clamp(float v, float min, float max) { return Math.min(max, Math.max(min, v)); }
}
