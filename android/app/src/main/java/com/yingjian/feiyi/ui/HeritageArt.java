package com.yingjian.feiyi.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import androidx.core.graphics.PathParser;

/** Vector frontispieces in a shared 360 x 148 layout, also rendered at print resolution. */
final class HeritageArt extends View {
    private static final int[] INKS = {0xff125450,0xff953523,0xff662438,0xff294875,0xffa03121,0xff345c47,0xff153e40};
    private static final int GOLD = 0xfff6d699;
    private static final int IVORY = 0xfffff3d4;
    private final int motif;
    private final android.graphics.Bitmap portrait;
    private final android.graphics.Bitmap scene;
    private final android.graphics.RectF bounds = new android.graphics.RectF();
    private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long entered;
    private final String title, subtitle;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    HeritageArt(Context context, int motif, String title, String subtitle) {
        super(context);
        this.motif = motif;
        portrait = motif < 0 ? null : readCell(context, motif, com.yingjian.feiyi.R.drawable.journey_people);
        scene = motif < 0 ? null : readCell(context, motif, com.yingjian.feiyi.R.drawable.interest_scenes);
        light.setColor(GOLD);
        this.title = title;
        this.subtitle = subtitle;
        setContentDescription(title + "，" + subtitle);
    }

    // Decode only the chosen cell. Keep the small gap between rows outside the crop.
    private static android.graphics.Bitmap readCell(Context context, int cell, int resource) {
        try (var stream = context.getResources().openRawResource(resource)) {
            var decoder = android.graphics.BitmapRegionDecoder.newInstance(stream, false);
            try {
                int x = (cell % 3) * 512, y = cell < 3 ? 0 : 512;
                return decoder.decodeRegion(new android.graphics.Rect(x,y,x+512,y+505), null);
            } finally { decoder.recycle(); }
        } catch (java.io.IOException e) {
            return null;
        }
    }

    @Override protected void onDraw(Canvas c) {
        float scale = Math.min(getWidth()/360f,getHeight()/148f);
        long time = android.os.SystemClock.uptimeMillis();
        if (entered == 0) entered = time;
        float t = (time-entered)/1000f;
        boolean moving = scene != null && (android.os.Build.VERSION.SDK_INT < 26
                || android.animation.ValueAnimator.areAnimatorsEnabled());
        paintCover(c,(getWidth()-360*scale)/2,(getHeight()-148*scale)/2,scale,moving ? t : -1);
        if (moving && isShown()) postInvalidateDelayed(40);
    }

    void drawCover(Canvas c, float left, float top, float scale) {
        paintCover(c,left,top,scale,-1);
    }

    private void paintCover(Canvas c, float left, float top, float scale, float t) {
        c.save();
        c.translate(left, top);
        c.scale(scale,scale);
        int ink = INKS[motif < 0 ? 6 : motif];
        path.reset();
        path.addRoundRect(0,0,360,148,14,14,Path.Direction.CW);
        c.clipPath(path);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0,0,340,180,ink,0xff151e2a, Shader.TileMode.CLAMP));
        c.drawRect(0,0,360,148,p);
        p.setShader(null);
        float rise = t < 0 ? 0 : (float)Math.exp(-5*t);
        if (scene != null) {
            float drift = t < 0 ? 0 : 6*(float)Math.sin(t*.48);
            bounds.set(66+drift,-71,372+drift,231);
            p.setColor(0xffffffff);
            p.setFilterBitmap(true);
            c.drawBitmap(scene,null,bounds,p);
            p.setShader(new LinearGradient(58,0,280,0,ink,ink & 0xffffff,Shader.TileMode.CLAMP));
            c.drawRect(0,0,360,148,p);
            p.setShader(null);
            for (int i=0;i<32;i++) {
                float a=i*2.4f+(t<0 ? 0 : t*.37f);
                float radius=23+(i*47)%101+90*rise;
                light.setAlpha(100+(int)(86*Math.sin(3*a+i)));
                c.drawCircle(260+radius*(float)Math.cos(a),74+radius*(float)Math.sin(a),
                        .52f+i%3*.36f+rise*1.7f,light);
            }
        } else {
        p.setColor(0x33f6d699);
        c.drawCircle(289,68,58,p);
        stroke(0x99f6d699,0.6f);
        c.drawCircle(289,68,62,p);
        for (int j=0;j<3;j++) {
            path.reset();
            path.moveTo(-1,148);
            for(int x=0;x<370;x+=3) {
                float y=(float)(126+j*9 - (10+14*Math.sin(x*.018+j)) * Math.sin(x*.049+j)
                        - 3*Math.sin(x*.138+j) - (x>190 ? (x-190)*.1 : 0));
                path.lineTo(x,y);
            }
            path.lineTo(370,150);
            path.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(j==0 ? 0x35789886 : j==1 ? 0x75233137 : 0x990f1f29);
            c.drawPath(path,p);
            stroke(0x89ebca88,.55f);
            c.drawPath(path,p);
        }
        }
        c.save();
        if (portrait != null) {
            p.setFilterBitmap(true);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xffffffff);
            float y = 47*rise + (t < 0 ? 0 : 1.6f*(float)Math.sin(t*1.9));
            bounds.set(211,5+y,358,150+y);
            c.drawBitmap(portrait,null,bounds,p);
        } else {
        c.translate(289,69);
        stroke(GOLD,1.5f);
        switch (motif) {
            case 0 -> {
                shape(c,"M-16,-44 L16,-44 Q8,-35 12,-22 C16,-8 51,-12 25,33 L18,40 H-18 L-25,33 C-51,-12 -16,-8 -12,-22 Q-8,-35 -16,-44Z",ink);
                c.drawOval(-16,-47,16,-41,p);
                line(c,"M-11,-24 H11 M-18,-14 Q0,-9 18,-14 M-26,27 Q0,34 26,27 M-24,32 Q0,38 24,32");
                c.translate(0,9);
                flower(c,14,8);
            }
            case 1 -> {
                flower(c,42,8);
                c.rotate(22.5f);
                flower(c,26,8);
                flower(c,11,6);
            }
            case 2 -> {
                shape(c,"M-36,-32 Q0,-48 36,-32 Q37,19 0,45 Q-37,19 -36,-32Z",ink);
                for(int side : new int[]{-1,1}) {
                    c.save();
                    c.scale(side,1);
                    line(c,"M0,-38 C0,-6 32,-13 32,-29 Q12,-25 7,-8 C3,6 13,9 8,16 L0,13 M6,1 Q16,-9 28,-5 Q19,8 6,1 M27,3 Q12,10 16,24 M0,21 L11,20 L0,28");
                    c.drawCircle(17,-1,2,p);
                    c.restore();
                }
                c.drawOval(-4,-28,4,-15,p);
            }
            case 3 -> {
                c.rotate(34);
                shape(c,"M-12,-49 H12 Q12,-36 18,-28 L15,-11 Q10,-4 16,0 L13,48 H-13 L-16,0 Q-10,-4 -15,-11 L-18,-28 Q-12,-36 -12,-49Z",ink);
                line(c,"M-13,-34 H13 M-13,39 H13");
                stroke(GOLD,.8f);
                for(int i=-3;i<=3;i++) c.drawLine(i*2.5f,-34,i*2.5f,39,p);
                for(int i=0;i<13;i++) c.drawCircle(-11,-28+5*i,.9f,p);
            }
            case 4 -> {
                line(c,"M0,-65 V-39 M-14,-39 H14 V-33 H-14 Z M-14,23 H14 V29 H-14 Z M0,29 V48 M-4,37 V52 M4,37 V52");
                c.drawOval(-36,-33,36,23,p);
                c.drawOval(-24,-33,24,23,p);
                c.drawOval(-10,-33,10,23,p);
                line(c,"M-31,-19 Q0,-25 31,-19 M-31,9 Q0,15 31,9");
            }
            case 5 -> {
                c.rotate(-15);
                shape(c,"M0,-46 L41,-13 L0,30 L-41,-13Z",ink);
                line(c,"M0,-46 V30 M-41,-13 Q0,-26 41,-13 M0,30 C25,36 -17,42 8,56 M-41,-13 Q-45,18 -24,25 M41,-13 Q45,18 24,25");
                c.translate(0,-6);
                flower(c,17,4);
            }
            default -> {
                c.drawCircle(0,-4,40,p);
                line(c,"M-46,21 L-17,-13 L-9,-6 L5,-30 L47,21 M-21,13 L0,-6 L23,15 M-2,-20 L5,-16 L10,-21 M-29,26 H34 M-14,33 H13");
                for(int i=0;i<12;i++) {
                    c.drawLine(0,-50,0,-45,p);
                    c.rotate(30);
                }
            }
        }
        }
        c.restore();
        p.setStyle(Paint.Style.FILL);
        p.setColor(GOLD);
        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(11);
        c.drawText(motif<0 ? "遗 境 智 游    /    探 索 护 照" : "遗 境 智 游    /    非 遗 人 格",20,32,p);
        if (motif<0) {
            stroke(0x99f5cd8c,.7f);
            c.drawRoundRect(6,6,354,142,10,10,p);
            c.drawRoundRect(9,9,351,139,8,8,p);
            p.setColor(0x4c000000);
            c.drawLine(14,0,14,148,p);
            p.setColor(0x59ffdf9c);
            c.drawLine(15,0,15,148,p);
            p.setStyle(Paint.Style.FILL);
        }
        p.setTextSize(29);
        p.setTypeface(Typeface.create("serif",Typeface.BOLD));
        p.setColor(IVORY);
        c.drawText(title,19,78,p);
        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(13);
        p.setTextScaleX(Math.min(1f, (portrait == null ? 200 : 185) / Math.max(1f,p.measureText(subtitle))));
        c.drawText(subtitle,21,106,p);
        p.setTextScaleX(1f);
        c.restore();
    }

    private void stroke(int color,float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(color);
        p.setStrokeWidth(width);
    }

    private void shape(Canvas c,String d,int ink) {
        p.setColor(ink);
        p.setStyle(Paint.Style.FILL);
        line(c,d);
        stroke(GOLD,1.5f);
        line(c,d);
    }

    private void line(Canvas c,String d) { c.drawPath(PathParser.createPathFromPathData(d),p); }

    private void flower(Canvas c,float size,int n) {
        c.save();
        for(int i=0;i<n;i++) {
            path.reset();
            path.moveTo(0,-size*.2f);
            path.quadTo(-size*.53f,-size*.6f,0,-size);
            path.quadTo(size*.53f,-size*.6f,0,-size*.2f);
            c.drawPath(path,p);
            c.drawLine(0,-size*.25f,0,-size*.68f,p);
            c.rotate(360f/n);
        }
        c.drawCircle(0,0,size*.16f,p);
        c.restore();
    }
}
