package com.yingjian.feiyi.feature.craft;

import java.util.Arrays;

/** A knot only affects a patch within sqrt(3.15) radii. Combine patches by
 * minimum pigment, independent of knot order. Coordinates include a bottom/right halo. */
final class DyeResist {
    private final int size,stride;
    private final float[] field;
    DyeResist(int size) {
        this.size=size;
        stride=size+1;
        field=new float[stride*stride];
        Arrays.fill(field,1);
    }
    void add(float cx,float cy,float radius,int tension) {
        float span=radius*1.78f, phase=cx*7.3f+cy*5.7f;
        int left=Math.max(0,(int)((cx-span)*size));
        int right=Math.min(size,(int)Math.ceil((cx+span)*size));
        int top=Math.max(0,(int)((cy-span)*size));
        int bottom=Math.min(size,(int)Math.ceil((cy+span)*size));
        for(int row=top;row<=bottom;row++){
            float dy=((row+.25f)/size-cy)/radius;
            for(int col=left;col<=right;col++){
                float dx=((col+.25f)/size-cx)/radius;
                float d2=dx*dx+dy*dy;
                if(d2>3.15f) continue;
                float d=(float)Math.sqrt(d2);
                double a=Math.atan2(dy,dx)+phase;
                float spread=(float)(1+.092*Math.cos(a*2-.4)+.054*Math.sin(a*3+.8));
                float pleat=(float)(.062*Math.sin(a*6+d*2.1)+.03*Math.cos(a*15-d*2.8));
                float edge=d*spread+pleat;
                float core=smooth((edge-.20f)/.83f);
                float opening=(float)(.68+.28*Math.cos(a*3+d*6));
                float outer=(float)(1.18+.062*Math.sin(a*5+1.2));
                float rings=band(edge,.72f,.18f)*.27f+band(edge,outer,.17f)*.37f*opening;
                float stain=core-rings*(.72f+.29f*tension);
                if(tension==0) stain+=.24f*(1-core);
                if(tension==2) stain-=.13f*(1-core);
                int index=row*stride+col;
                field[index]=Math.max(0,Math.min(stain,field[index]));
            }
        }
    }

    float sample(int x,int y) {
        int i=(y>>1)*stride+(x>>1);
        float a=field[i];
        if((x&1)!=0) a=(a+field[i+1])*.5f;
        if((y&1)==0) return a;
        i+=stride;
        float b=(x&1)==0 ? field[i] : (field[i]+field[i+1])*.5f;
        return (a+b)*.5f;
    }

    private static float band(float v,float center,float width) {
        return smooth(1-Math.abs(v-center)/width);
    }
    private static float smooth(float v) {
        v=Math.max(0,Math.min(1,v));
        return v*v*(3-2*v);
    }
}
