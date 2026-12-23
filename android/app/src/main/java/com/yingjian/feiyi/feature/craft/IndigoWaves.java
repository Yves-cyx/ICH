package com.yingjian.feiyi.feature.craft;

/** Damped wave equation, in vat coordinates [0,1]. Fixed steps keep taps consistent at 30/60/90 Hz. */
final class IndigoWaves {
    static final int N = 128;
    private static final float STEP = 1f/60f;
    private float[] field = new float[N*N], previous = new float[N*N];
    private final int[] left = new int[N], right = new int[N];
    private final float[] decay = new float[N*N];
    private float remainder;

    IndigoWaves() {
        for (int y=1; y<N-1; y++) {
            float v=(y+.5f)/N-.5f;
            int span=(int)(N*Math.sqrt(.25f-v*v));
            left[y]=Math.max(1,N/2-span);
            right[y]=N-left[y];
            for(int x=left[y];x<right[y];x++) {
                float u=(x+.5f)/N-.5f;
                float rim=Math.max(0, (u*u+v*v-.19f)/.06f);
                decay[y*N+x]=.978f-.22f*rim;
            }
        }
    }

    void disturb(float u,float v,float radius,float force) {
        float cx=u*N-.5f, cy=v*N-.5f;
        int r=Math.max(2,Math.round(radius*N));
        for(int y=Math.max(1,(int)cy-r);y<=Math.min(N-2,(int)cy+r+1);y++) {
            float dy=y-cy;
            for(int x=Math.max(left[y],(int)cx-r);x<Math.min(right[y],(int)cx+r+2);x++) {
                float dx=x-cx, f=1-(dx*dx+dy*dy)/(r*r);
                if (f<=0) continue;
                int k=y*N+x;
                previous[k]=field[k]-Math.max(-1.4f,Math.min(1.4f,field[k]-previous[k]+force*f*f));
            }
        }
    }

    void advance(float dt) {
        remainder+=Math.max(0,Math.min(.1f,dt));
        while(remainder+1e-7f>=STEP) {
            remainder-=STEP;
            for(int y=1;y<N-1;y++) {
                int end=y*N+right[y];
                for(int k=y*N+left[y];k<end;k++) {
                    float h=field[k];
                    float lap=field[k-1]+field[k+1]+field[k-N]+field[k+N]-4*h;
                    previous[k]=h + (h-previous[k])*decay[k]+.397f*lap-.0015f*h;
                }
            }
            float[] tmp=previous;
            previous=field;
            field=tmp;
        }
    }

    float height(float u,float v) {
        int x=Math.min(N-1,Math.max(0,(int)(u*N)));
        int y=Math.min(N-1,Math.max(0,(int)(v*N)));
        return field[y*N+x];
    }

    float[] heights() { return field; }
}
