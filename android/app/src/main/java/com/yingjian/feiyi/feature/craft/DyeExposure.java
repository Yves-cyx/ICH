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

    // Dye creeps upward along the fibres above a held waterline. Sample the time
    // at the deepest waterline, so a brief plunge cannot inherit a long shallow soak.
    float penetration(float x, float y, float depth) {
        if (depth <= 0) return 0;
        if (depth >= 1) return 1;
        int band = Math.min(BANDS-1,(int)Math.ceil((1f-depth)*(BANDS-1)));
        float wick = .105f * (float)Math.sqrt(Math.min(1, seconds[band]/3.5f));
        float ripple = .029f*(float)Math.sin(x*17+y*3) + .012f*(float)Math.cos(x*47);
        float fibre = .014f*(float)Math.sin(x*111+y*5) + .008f*(float)Math.cos(x*77-y*3);
        float t = (y-1 + depth*1.095f + wick + ripple + fibre)/.13f;
        t = Math.max(0,Math.min(1,t));
        float full = Math.max(0, (depth-.91f)/.09f);
        return full+(1-full)*t*t*(3-2*t);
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
