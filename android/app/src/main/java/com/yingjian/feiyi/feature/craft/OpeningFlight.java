package com.yingjian.feiyi.feature.craft;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Transient material at the edges of the work. Never drawn into the saved print. */
final class OpeningFlight {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curl = new Path();
    private float previous, launched = -10f;

    OpeningFlight() {
        curl.moveTo(-1, -.18f);
        curl.quadTo(-.35f, -.8f, 1, -.28f);
        curl.quadTo(.5f, .7f, -.76f, .38f);
        curl.close();
    }

    // Fire once on the outward stroke. Slow pulls and button opens share the same flight time.
    void offcuts(Canvas c, float width, float height, float size, float reveal, float time) {
        if (previous < .42f && reveal >= .42f && previous > 0) launched = time;
        previous = reveal;
        if (reveal == 0) launched = -10f;
        float elapsed = time - launched;
        if (elapsed < 0 || elapsed > 1.65f) return;
        for (int i = 0; i < 36; i++) {
            float p = (elapsed - (i % 5)*.058f) / (1.06f + .09f*(i%4));
            if (p <= 0 || p >= 1) continue;
            double angle = i * 2.39996;
            float distance = size * (.28f + (.51f + .022f*(i%7))*p*(2-p));
            float x = width*.5f + (float)Math.cos(angle)*distance + size*.09f*p*(float)Math.sin(7*p+i);
            float y = height*.5f + (float)Math.sin(angle)*distance + size*p*(.71f*p-.46f);
            float r = size*(.009f + (i%5)*.003f);
            float turn = (float)Math.cos(12*p + angle);
            int alpha = (int)(235 * Math.min(1, Math.min(12*p, 3*(1-p))));
            c.save();
            c.translate(x,y);
            c.rotate(i*47 + p*(i%2==0 ? 310 : -440));
            c.scale(r, r*turn);
            paint.setColor((alpha<<24) | (turn>0 ? 0xcc2111 : 0x831211));
            c.drawPath(curl, paint);
            paint.setColor((alpha<<24) | 0xffb751);
            c.drawOval(-.82f,-.35f,.33f,-.17f,paint);
            c.restore();
        }
    }

    // Droplets leave the wet hem with lateral momentum, then fall under gravity.
    void drops(Canvas c, RectF cloth, float open) {
        if (open <= .09f || open >= 1) return;
        float width = cloth.width();
        for (int i = 0; i < 46; i++) {
            float p = (open - .09f - (i%8)*.042f) / .6f;
            if (p <= 0 || p >= 1) continue;
            float side = i%2 == 0 ? -1 : 1;
            float vx = .16f + .039f*(i%7);
            float vy = -.11f - .066f*(i%9);
            float x = cloth.centerX() + width*side*(.45f + p*vx);
            float y = cloth.top + cloth.height()*(.04f + .041f*((i*13)%23) + p*(vy + .93f*p));
            float r = width*(.003f + (i%5)*.0017f);
            int alpha = (int)(235*Math.min(1,Math.min(10*p,4*(1-p))));
            c.save();
            c.translate(x,y);
            c.rotate((float)Math.toDegrees(Math.atan2(vy+1.86f*p,side*vx)));
            c.scale(r*(1.1f+Math.abs(vy+1.86f*p)), r);
            paint.setColor((alpha<<24) | 0x244b75);
            c.drawCircle(0,0,1,paint);
            paint.setColor((alpha<<24) | 0x85cbe6);
            c.drawCircle(-.12f,0,.8f,paint);
            paint.setColor((alpha<<24) | 0xfff9ec);
            c.drawCircle(-.36f,-.29f,.34f,paint);
            c.restore();
        }
    }
}
