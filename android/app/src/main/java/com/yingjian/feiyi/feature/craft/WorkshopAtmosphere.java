package com.yingjian.feiyi.feature.craft;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** Moving light lives behind the working material and is never included in exports. */
final class WorkshopAtmosphere {
    enum Scene {
        PAPER(0xff2b1b14, 0xffffc075), DYE(0xff112f43, 0xff84dfff), TYPE(0xff302017, 0xffffb878);

        final int ground;
        final int light;

        Scene(int ground, int light) {
            this.ground = ground;
            this.light = light;
        }
    }

    private final Bitmap photo;
    private final Scene scene;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF image = new RectF();
    private final Shader light;
    private final Path leaf = new Path();
    private final Path[] hills = new Path[3];
    private final Shader sky;
    private final Shader sunset = new RadialGradient(0, 0, 1f,
            new int[]{0xfffffae5, 0x9effe9aa, 0x00ffd67c}, null, Shader.TileMode.CLAMP);
    private final Shader vignette = new RadialGradient(0, 0, 1f,
            new int[]{0x00000000, 0x00000000, 0xa0000000}, new float[]{0f, .52f, 1f}, Shader.TileMode.CLAMP);
    private final long started = SystemClock.uptimeMillis();
    private float seconds;
    private long reactionAt = -1L;
    private float reactionX;
    private float reactionY;

    WorkshopAtmosphere(Context context, int imageResource, Scene scene) {
        photo = BitmapFactory.decodeResource(context.getResources(), imageResource);
        this.scene = scene;
        sky = new LinearGradient(0, 0, 0, 1, scene == Scene.DYE ?
                new int[]{0xff81adba, 0xfff4e8ca, 0xffa5b9a4} :
                new int[]{0xffe8ae70, 0xffffebbf, 0xffdc9753}, null, Shader.TileMode.CLAMP);
        leaf.moveTo(0,0);
        leaf.quadTo(.038f,-.03f,.13f,.025f);
        leaf.quadTo(.061f,.023f,0,0);
        for (int j = 0; j < hills.length; j++) {
            Path ridge = hills[j] = new Path();
            ridge.moveTo(-.2f, 1);
            for(int i = -10; i <= 110; i++) {
                float x = i*.01f;
                ridge.lineTo(x, .61f + j*.12f + .07f*wave(x*9+j*2)
                        + .031f*wave(x*22+j*7) + .008f*wave(x*81+j));
            }
            ridge.lineTo(1.1f,1);
            ridge.close();
        }
        light = new RadialGradient(0, 0, 1f, new int[]{(scene.light & 0xffffff) | 0x62_000000,
                (scene.light & 0xffffff) | 0x25_000000, scene.light & 0xffffff},
                new float[]{0f, .36f, 1f}, Shader.TileMode.CLAMP);
    }

    void react(float x, float y) {
        reactionX = x;
        reactionY = y;
        reactionAt = SystemClock.uptimeMillis();
    }

    float time() { return seconds; }


    void locate(RectF bounds, float left, float top, float right, float bottom) {
        bounds.set(image.left + left * image.width(), image.top + top * image.height(),
                image.left + right * image.width(), image.top + bottom * image.height());
    }

    void draw(Canvas canvas, View view, float intensity) {
        float w = view.getWidth();
        float h = view.getHeight();
        if (w <= 0 || h <= 0) return;
        seconds = (SystemClock.uptimeMillis() - started) * .001f;
        canvas.drawColor(scene.ground);
        if (photo != null) {
            float scale = 1.06f * Math.max(w / photo.getWidth(), h / photo.getHeight());
            float centerX = w * (.5f + .018f * wave(seconds * .31f));
            float centerY = h * (.5f + .014f * wave(seconds * .25f));
            float halfWidth = photo.getWidth() * scale * .5f;
            float halfHeight = photo.getHeight() * scale * .5f;
            image.set(centerX - halfWidth, centerY - halfHeight, centerX + halfWidth, centerY + halfHeight);
            paint.setAlpha(255);
            canvas.drawBitmap(photo, null, image, paint);
        }
        halo(canvas, light, w * (.43f + .16f * wave(seconds * .40f)), h * .38f,
                w * .78f, h * .63f, 108 + (int) (intensity * 97f));
        halo(canvas, vignette, w * .5f, h * .48f, w * .8f, h * .78f, 255);
        if (scene != Scene.DYE) drawDust(canvas, w, h);
        bamboo(canvas, w, h, 44);
        if (view.getWindowVisibility() == View.VISIBLE && view.isShown()) view.postInvalidateOnAnimation();
    }

    // The backdrop cross-fades as the actual artwork opens. Never used for PNG output.
    void outlook(Canvas c, float w, float h, float amount) {
        if (amount <= 0f) return;
        int saved = amount < 1f ? c.saveLayerAlpha(0,0,w,h,Math.round(amount*255)) : c.save();
        c.save();
        c.scale(w,h);
        paint.setShader(sky);
        paint.setAlpha(255);
        c.drawRect(0,0,1,1,paint);
        paint.setShader(null);
        for (int j = 0; j < hills.length; j++) {
            paint.setColor(scene == Scene.DYE ? 0x69416a70 : 0x42754120);
            c.save();
            c.translate(.021f*wave(seconds*.38f+j),0);
            c.drawPath(hills[j],paint);
            c.restore();
        }
        c.restore();
        // Use physical pixels here to keep the sun and the window mouldings round and even.
        float sx = w * (.27f + .1f*wave(seconds*.47f));
        halo(c,sunset,sx,h*.19f,w*.58f,w*.58f,228);
        paint.setColor(0xfafff7d8);
        c.drawCircle(sx,h*.19f,.066f*w,paint);
        bamboo(c,w,h,scene == Scene.DYE ? 117 : 81);
        if (scene == Scene.PAPER) {
            float unit = Math.min(w,h);
            for (int j = 0; j <= 4; j++) {
                float size = (j == 0 || j == 4) ? .032f*unit : .006f*unit;
                float x = j*w/4f, y = j*h/4f;
                paint.setColor(0xff68371c);
                c.drawRect(x-size,0,x+size,h,paint);
                c.drawRect(0,y-size,w,y+size,paint);
                paint.setColor(0xffaf6b36);
                c.drawRect(x+size,0,x+size+.003f*unit,h,paint);
                c.drawRect(0,y+size,w,y+size+.003f*unit,paint);
            }
        }
        c.restoreToCount(saved);
        paint.setAlpha(255);
    }

    private void bamboo(Canvas c, float w, float h, int alpha) {
        c.save();
        c.translate(w, h*.04f);
        c.scale(-w,w);
        paint.setColor((alpha << 24) | 0x172718);
        paint.setStrokeWidth(.005f);
        for (int k=0;k<3;k++) {
            c.save();
            c.translate(-.09f,k*.13f);
            c.rotate(12 + k*15 + 8*wave(seconds*1.8f+k));
            c.drawLine(0,0,.51f,0,paint);
            for (int j=0;j<10;j++) {
                c.save();
                c.translate(.08f+.046f*j,0);
                c.rotate((j%2==0 ? 1 : -1)*(31+17*wave(seconds*2.3f-j*.4f+k)));
                c.drawPath(leaf,paint);
                c.restore();
            }
            c.restore();
        }
        c.restore();
        paint.setAlpha(255);
    }

    void drawReaction(Canvas canvas, float width) {
        if (reactionAt < 0L) return;
        float age = (SystemClock.uptimeMillis() - reactionAt) / 680f;
        if (age >= 1f) return;
        float r = width * (.08f + .21f * age);
        halo(canvas, light, reactionX, reactionY, r, r, (int) (212f * (1f - age)));
    }

    private void drawDust(Canvas canvas, float width, float height) {
        for (int i = 0; i < 27; i++) {
            float life = (seconds * (.034f + .003f * (i % 4)) + i * .173f) % 1f;
            float x = width * (.20f + (i % 7) * .096f + .042f * wave(seconds * .5f + i));
            float y = height * (.12f + (1f - life) * .66f);
            int alpha = (int) ((96 - (i % 4) * 11) * wave(life * (float) Math.PI));
            paint.setColor((alpha << 24) | (scene.light & 0xffffff));
            canvas.drawCircle(x, y, Math.max(.75f, width * (.0009f + .0005f * (i % 3))), paint);
        }
    }

    private void halo(Canvas canvas, Shader shader, float x, float y, float width, float height, int alpha) {
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(width, height);
        paint.setShader(shader);
        paint.setAlpha(alpha);
        canvas.drawCircle(0, 0, 1f, paint);
        paint.setShader(null);
        paint.setAlpha(255);
        canvas.restore();
    }

    private static float wave(float angle) { return (float) Math.sin(angle); }
}
