package com.yingjian.feiyi.feature.craft;

import java.util.Arrays;

/** Damped cloth displacement in fractions of the sheet, independent of device pixels. */
final class HangingCloth {
    private static final int N = 12, STRIDE = N + 1, COUNT = STRIDE * STRIDE;
    private static final float STEP = 1f / 120;
    private final float[] x = new float[COUNT], y = new float[COUNT];
    // Position Verlet with pinned pegs. Compute the next frame separately so
    // the spring stencil always reads neighbours at the same instant.
    private float[] previousX=new float[COUNT], previousY=new float[COUNT];
    private final float[] nextX=new float[COUNT], nextY=new float[COUNT];
    private final float[] weight = new float[COUNT];
    private float targetX, targetY, carry;
    private boolean held;

    void reset() {
        Arrays.fill(x, 0);
        Arrays.fill(y, 0);
        Arrays.fill(previousX, 0);
        Arrays.fill(previousY, 0);
        carry = 0;
        release();
    }

    void grip(float u, float v) {
        held = true;
        targetX = targetY = 0;
        for (int i = 0; i < COUNT; i++) {
            float du = i % STRIDE / (float) N - u;
            float dv = i / STRIDE / (float) N - v;
            weight[i] = (float) Math.exp(-14 * (du * du + dv * dv));
        }
    }

    void pull(float dx, float dy) {
        targetX = clamp(dx, .24f);
        targetY = Math.max(-.32f, Math.min(.12f, dy));
    }

    void release() { held = false; }

    void advance(float seconds, float dt) {
        carry += Math.min(.066f, Math.max(0, dt));
        while (carry >= STEP) {
            carry -= STEP;
            float t = seconds - carry;
            for (int i = 0; i < COUNT; i++) {
                int col = i % STRIDE, row = i / STRIDE;
                if (row == 0 && (col == 1 || col == N-1)) continue;
                float u = col / (float)N, v = row / (float)N;
                float gust = (float)Math.sin(t*2.9 - v*3.8 - u*2.2);
                float ripple = (float)Math.sin(t*4.2 - u*8 + v*1.7);
                float k = held ? weight[i]*360 : 0;
                float drag = 5.8f + k * .062f;
                float ax = 3.7f*v*gust + 1.65f*v*ripple + 235*laplacian(x,i,col,row)
                        - 42*x[i] + k*(targetX-x[i]);
                float ay = 1.4f*v - 2.9f*v*ripple + 210*laplacian(y,i,col,row)
                        - 57*y[i] + k*(targetY-y[i]);
                float damping=1-drag*STEP;
                nextX[i]=clamp(x[i]+(x[i]-previousX[i])*damping+ax*STEP*STEP,.28f);
                nextY[i]=clamp(y[i]+(y[i]-previousY[i])*damping+ay*STEP*STEP,.34f);
            }
            System.arraycopy(x,0,previousX,0,COUNT);
            System.arraycopy(y,0,previousY,0,COUNT);
            System.arraycopy(nextX,0,x,0,COUNT);
            System.arraycopy(nextY,0,y,0,COUNT);
        }
    }

    private static float laplacian(float[] a, int i, int c, int r) {
        return a[c>0 ? i-1 : i] + a[c<N ? i+1 : i] +
                a[r>0 ? i-STRIDE : i] + a[r<N ? i+STRIDE : i] - 4*a[i];
    }

    private static float clamp(float x, float limit) { return Math.max(-limit, Math.min(limit,x)); }
    float dx(float u,float v) { return sample(x,u,v); }
    float dy(float u,float v) { return sample(y,u,v); }

    private static float sample(float[] a, float u, float v) {
        float sx = Math.max(0,Math.min(1,u))*N, sy = Math.max(0,Math.min(1,v))*N;
        int c = Math.min(N-1,(int)sx), r = Math.min(N-1,(int)sy);
        int i = r * STRIDE + c;
        float f = sx-c, g = sy-r;
        return (1-g)*((1-f)*a[i]+f*a[i+1]) + g*((1-f)*a[i+STRIDE]+f*a[i+STRIDE+1]);
    }
}
