package com.yingjian.feiyi.feature.craft;

/** Each strip retains its dye when lifted, while submerged fibres keep absorbing indigo. */
final class DyeExposure {
    static final int BANDS = 37;
    private final float[] seconds = new float[BANDS];

    void soak(float depth, float dt) {
        if (depth <= 0 || dt <= 0) return;
        for (int i = 0; i < BANDS; i++) {
            float wet = Math.max(0, Math.min(1, (depth - 1 + i / (float)(BANDS-1)) * 13 + 1f));
            seconds[i] = Math.min(5, seconds[i] + dt * wet);
        }
    }

    float strength(float y) {
        float pos = y * (BANDS - 1);
        int i = Math.max(0, Math.min(BANDS-2, (int)pos));
        float t = seconds[i] + (seconds[i+1]-seconds[i]) * (pos-i);
        return .52f + .48f * Math.min(1f, t / 3.5f);
    }

    void restore(float[] saved) {
        if (saved == null) java.util.Arrays.fill(seconds, 0);
        else if (saved.length == BANDS) System.arraycopy(saved,0,seconds,0,BANDS);
    }

    float[] snapshot() { return seconds.clone(); }
}
