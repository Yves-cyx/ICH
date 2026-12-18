package com.yingjian.feiyi.feature.waterfall;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Small mirror of the camera field. Geometry stays in device pixels outside the stage transform. */
final class HandPanel {
    // MediaPipe landmark pairs: thumb, four fingers and the closed palm.
    private static final int[] BONES = {
            0,1, 1,2, 2,3, 3,4,
            5,6, 6,7, 7,8,
            9,10, 10,11, 11,12,
            13,14, 14,15, 15,16,
            17,18, 18,19, 19,20,
            0,5, 5,9, 9,13, 13,17, 17,0
    };
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] lines = new float[BONES.length*2];
    private final float[] dots = new float[TrackedHand.COUNT*2];
    private TrackedHand first, second;

    HandPanel() {
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    void setHands(TrackedHand first, TrackedHand second) {
        if (first!=null) this.first=first;
        if (second!=null) this.second=second;
    }

    void clear() {
        first=second=null;
    }

    void draw(Canvas c, int width, int height, int insetLeft, int insetBottom,
              HandMotion motion, CurtainStory story, long now) {
        float w = Math.min(width*.19f, height*.41f);
        float h = w*.75f;
        float x = Math.max(insetLeft+height*.012f, width*.023f);
        float y = height-h-Math.max(insetBottom+height*.025f,height*.109f);
        float radius = w*.028f;
        c.save();
        c.translate(x,y);
        paint.setStyle(Paint.Style.FILL);
        float leftAlpha=motion.left.opacity(now),rightAlpha=motion.right.opacity(now);
        paint.setColor(leftAlpha+rightAlpha==0 ? 0x99070403 : 0xf7000000);
        c.drawRoundRect(0,0,w,h,radius,radius,paint);
        paint.setColor(0xdeceaf78);
        paint.setStrokeWidth(Math.max(1,w*.0075f));
        paint.setStyle(Paint.Style.STROKE);
        c.drawRoundRect(0,0,w,h,radius,radius,paint);
        paint.setStyle(Paint.Style.FILL);
        if (first!=null && leftAlpha>0)
            drawHand(c,first,w,h,leftAlpha,motion.left.current,story.engaged(-1));
        if (second!=null && rightAlpha>0)
            drawHand(c,second,w,h,rightAlpha,motion.right.current,story.engaged(1));
        c.restore();
    }

    private void drawHand(Canvas c, TrackedHand hand, float w, float h, float alpha,
                          CurtainStory.Finger filtered,boolean active) {
        // Fit the rotated camera frame without stretching the hand or cropping fingertips.
        float pad = w*.04f;
        float spanX = Math.min(w-2*pad,(h-2*pad)*hand.aspect);
        float spanY = spanX/hand.aspect;
        for (int i=0; i<TrackedHand.COUNT; i++) {
            dots[i*2] = (w-spanX)*.5f + hand.x(i)*spanX;
            dots[i*2+1] = (h-spanY)*.5f + hand.y(i)*spanY;
        }
        int tip = TrackedHand.INDEX_TIP*2;
        if (filtered!=null) {
            dots[tip]=(w-spanX)*.5f + filtered.x()*spanX;
            dots[tip+1]=(h-spanY)*.5f + filtered.y()*spanY;
        }
        for (int i=0; i<BONES.length; i++) {
            lines[i*2] = dots[BONES[i]*2];
            lines[i*2+1] = dots[BONES[i]*2+1];
        }
        paint.setColor(0xe36ac2bd);
        paint.setAlpha(Math.round(227*alpha));
        paint.setStrokeWidth(w*.008f);
        c.drawLines(lines,paint);
        paint.setColor(0xff88dbd3);
        paint.setAlpha(Math.round(255*alpha));
        paint.setStrokeWidth(w*.021f);
        c.drawPoints(dots,paint);
        if (filtered!=null) {
            float tx=filtered.x(),ty=filtered.y();
            paint.setStrokeWidth(w*.012f);
            paint.setColor(0xffffb068);
            if (tx<.08f || tx>.92f) {
                float x=tx<.08f ? .01f*w : .99f*w;
                c.drawLine(x,h*.32f,x,h*.68f,paint);
            }
            if (ty<.08f || ty>.92f) {
                float y=ty<.08f ? .01f*h : .99f*h;
                c.drawLine(w*.32f,y,w*.68f,y,paint);
            }
            if (active) {
                paint.setColor(0x55ffbd37);
                c.drawCircle(dots[tip],dots[tip+1],w*.051f,paint);
            }
            paint.setColor(active ? 0xffffd466 : 0xff88dbd3);
        }
        c.drawCircle(dots[tip],dots[tip+1],w*.024f,paint);
    }
}
