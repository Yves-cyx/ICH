package com.yingjian.feiyi.feature.craft;

import android.os.SystemClock;
import android.view.View;

/** One material operation on the same clock as the continuously rendered workbench. */
final class CraftMotion implements Runnable {
    interface Update { void apply(float t); }
    private final View view;
    private final long duration;
    private final Update update;
    private final Runnable finished;
    private final long start = SystemClock.uptimeMillis();

    CraftMotion(View view, long duration, Update update, Runnable finished) {
        this.view = view;
        this.duration = Math.max(1, duration);
        this.update = update;
        this.finished = finished;
        view.postOnAnimation(this);
    }

    @Override public void run() {
        float t = Math.min(1f, (SystemClock.uptimeMillis() - start) / (float) duration);
        update.apply(t);
        view.invalidate();
        if (t < 1f) view.postOnAnimation(this);
        else finished.run();
    }

    void cancel() { view.removeCallbacks(this); }

    static float ease(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }
}
