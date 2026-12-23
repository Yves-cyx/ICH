package com.yingjian.feiyi.feature.craft;

import android.content.Context;
import android.graphics.*;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The three mounts only hold sampled copies. Never rasterize into the user's PNG. */
final class YardCollection {
    private static final int GRID = 16;
    private final float[] xy = new float[2*(GRID+1)*(GRID+1)];
    private final int[] tint = new int[(GRID+1)*(GRID+1)];
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final ColorFilter shadow = new PorterDuffColorFilter(0xff4d1c09,PorterDuff.Mode.SRC_IN);
    private final RectF box = new RectF();
    private final Shader moon = new RadialGradient(278,284,170,0xfffff7d1,0xffd39a57,Shader.TileMode.CLAMP);
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private record Mount(CraftWorks.SavedWork work, Bitmap image) {}
    private Mount[] mounted = new Mount[3];
    private int generation;

    void reload(CourtyardView yard) {
        Context app = yard.getContext().getApplicationContext();
        int request = ++generation;
        Mount[] last = mounted;
        loader.execute(() -> {
            Mount[] fresh = new Mount[3];
            int remaining = 3;
            for (CraftWorks.SavedWork work : CraftWorks.listSaved(app)) {
                File file = work.file();
                CraftWorks.UploadMetadata meta = CraftWorks.parseMetadata(file);
                if (meta == null) continue;
                int slot = switch (meta.kind()) {
                    case "paper_cut" -> 0;
                    case "tie_dye" -> 1;
                    case "wood_type" -> 2;
                    default -> -1;
                };
                if (slot < 0 || fresh[slot] != null) continue;
                if (last[slot] != null && last[slot].work.file().equals(file)) {
                    fresh[slot] = last[slot];
                } else {
                    Bitmap image = CraftWorks.decodeImage(file, 580);
                    if (image == null) continue;
                    fresh[slot] = new Mount(work, image);
                }
                if (--remaining == 0) break;
            }
            yard.post(() -> {
                if (request != generation) return;
                mounted = fresh;
                yard.invalidate();
            });
        });
    }

    void close() {
        generation++;
        loader.shutdownNow();
    }

    boolean has(int page) { return mounted[page] != null; }

    CraftWorks.SavedWork hit(float x, float y) {
        if (has(0) && Math.hypot(x-289,y-326)<122) return mounted[0].work;
        if (has(1) && x>680 && x<865 && y>282 && y<535) return mounted[1].work;
        if (has(2) && x>1320 && x<1488 && y>245 && y<489) return mounted[2].work;
        return null;
    }

    void draw(Canvas c, float center, float time, StudioObjects objects) {
        if (has(0) && center<800) window(c, mounted[0].image, time, objects);
        if (has(1) && Math.abs(center-776)<600) cloth(c, mounted[1].image, time);
        if (has(2) && center>790) scroll(c, mounted[2].image, time, objects);
    }

    private void window(Canvas c, Bitmap art, float t, StudioObjects objects) {
        ink.setColor(0x720f0803);
        c.drawCircle(292,330,128,ink);
        for(int i=0;i<3;i++) {
            ink.setColor(0x32331d0d);
            c.drawCircle(291+i*2,329+i*2,127+i,ink);
        }
        ink.setColor(0xff613115);
        c.drawCircle(289,326,127,ink);
        ink.setShader(moon);
        c.drawCircle(289,326,124,ink);
        ink.setShader(null);
        ink.setStyle(Paint.Style.FILL);
        c.save();
        c.rotate(1.3f*(float)Math.sin(1.6f*t),289,326);
        box.set(212,249,366,403);
        ink.setColor(0x22000000);
        ink.setColorFilter(shadow);
        c.save();
        c.translate(2,3);
        c.drawBitmap(art,null,box,ink);
        c.restore();
        ink.setColorFilter(null);
        ink.setColor(0xffffffff);
        c.drawBitmap(art,null,box,ink);
        c.restore();
        ink.setColor(((int)(18+12*Math.sin(t*2))<<24)|0xffbd47);
        c.drawCircle(289,326,112,ink);
        c.save();
        c.translate(289,326);
        objects.pendant(c,0,125,55,(float)Math.sin(t*2)*6);
        objects.ring(c,139);
        c.restore();
    }

    // The top hem is fixed. Increasing displacement towards the bottom gives the
    // hanging textile a travelling fold; shading follows the local wave slope.
    private void cloth(Canvas c, Bitmap art, float t) {
        int k=0;
        for(int row=0;row<=GRID;row++) {
            float v=row/(float)GRID;
            for(int col=0;col<=GRID;col++) {
                float u=col/(float)GRID;
                float phase=u*13-v*4+t*2.8f;
                float wind=(float)Math.sin(phase);
                xy[k*2]=663+211*u+v*(8*wind+6*(float)Math.sin(t*2));
                xy[k*2+1]=287-8*u+v*(252+wind*6+5*(float)Math.cos(u*25+t));
                int light=(int)(220+20*Math.cos(phase)+14*Math.sin(u*31+v*1.8));
                tint[k++]=Color.rgb(light-7,light,light);
            }
        }
        ink.setColor(0xffffffff);
        c.drawBitmapMesh(art,GRID,GRID,xy,0,tint,0,ink);
        for(int i=0;i<2;i++) {
            c.save();
            c.translate(680+176*i,284-i*7);
            c.rotate(i==0?-7:6);
            ink.setColor(0xff693018);
            c.drawRoundRect(-4,-9,5,19,2,2,ink);
            ink.setColor(0xffecb977);
            c.drawRoundRect(-4,-9,2,18,2,2,ink);
            ink.setColor(0xff7c4122);
            c.drawCircle(0,3,2,ink);
            c.restore();
        }
    }

    private void scroll(Canvas c, Bitmap art, float t, StudioObjects objects) {
        c.save();
        c.translate(1404,236);
        c.rotate(1.7f*(float)Math.sin(1.9f*t));
        ink.setColor(0x9c180b06);
        c.drawRect(-77,19,92,262,ink);
        objects.silk(c,-84,10,84,254);
        ink.setColor(0xffd3a25e);
        c.drawRect(-73,34,73,230,ink);
        box.set(-71,36,71,228);
        ink.setColor(0xffffffff);
        c.drawBitmap(art,null,box,ink);
        objects.pendant(c,0,254,37,(float)Math.sin(t*2)*5);
        objects.rail(c,false,0,10,190,255);
        objects.rail(c,false,0,254,190,255);
        c.restore();
    }
}
