package com.yingjian.feiyi.feature.viewer;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Stage projection and tracing guides share the same three museum sources. */
public final class PuppetRenderer {
    private static final ExecutorService DECODER = Executors.newSingleThreadExecutor();
    private static volatile Pictures pictures;
    private record Pictures(Bitmap scholar, Bitmap lady, Bitmap[] general, Bitmap valley) {}
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final PuppetPose pose = new PuppetPose();
    private final RectF photo = new RectF(0, 0, 451, 624);
    private final RectF scene = new RectF();
    private Shader light, shade;
    private int w, h, mode = -1;
    private boolean on;
    private final ColorMatrixColorFilter[] tints = new ColorMatrixColorFilter[6];

    public PuppetRenderer(View target) {
        if (pictures == null) {
            WeakReference<View> repaint = new WeakReference<>(target);
            AssetManager assets = target.getContext().getApplicationContext().getAssets();
            DECODER.execute(() -> {
                try {
                    if (pictures == null) {
                        String[] parts = {"body", "upper", "forearm", "hand"};
                        Bitmap[] warrior = new Bitmap[4];
                        for (int i = 0; i < parts.length; i++)
                            warrior[i] = read(assets, "viewer/puppet/" + parts[i] + ".png", 1);
                        pictures = new Pictures(read(assets, "lantern/scholar.jpg", 2),
                                read(assets, "lantern/lady.jpg", 2), warrior,
                                read(assets, "waterfall/mountain.png", 2));
                    }
                } catch (IOException unreadable) {
                    android.util.Log.w("PuppetRenderer", "Stage artwork unavailable", unreadable);
                }
                View view = repaint.get();
                if (view != null) view.postInvalidate();
            });
        }
    }

    private static Bitmap read(AssetManager assets, String name, int sample) throws IOException {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        try (InputStream stream = assets.open(name)) {
            Bitmap image = BitmapFactory.decodeStream(stream, null, opts);
            if (image == null) throw new IOException("Invalid " + name);
            return image;
        }
    }

    public boolean ready() { return pictures != null; }

    // Light table photographs have an ochre linen ground. Project only the darker
    // leather onto the scene, keeping the original thread and cut-work visible.
    private ColorMatrixColorFilter tint(String palette, boolean general) {
        int index = "indigo".equals(palette) ? 1 : "amber".equals(palette) ? 2 : 0;
        int slot = index + (general ? 3 : 0);
        if (tints[slot] != null) return tints[slot];
        float r = index == 0 ? 1.18f : index == 1 ? .30f : 1.20f;
        float g = index == 0 ? .41f : index == 1 ? .76f : .72f;
        float b = index == 0 ? .20f : index == 1 ? .95f : .14f;
        float contrast = general ? .68f : .81f;
        float[] matrix = {
            contrast*r, 0, 0, 0, 9+29*r,
            contrast*g, 0, 0, 0, 8+16*g,
            contrast*b, 0, 0, 0, 9+20*b,
            general ? 0 : .8f, general ? 0 : -1.6f, general ? 0 : -4.95f, 1, general ? 0 : 190
        };
        return tints[slot] = new ColorMatrixColorFilter(matrix);
    }

    public void curtain(Canvas canvas, int width, int height, int backdrop, boolean lit) {
        if (w != width || h != height || mode != backdrop || on != lit) {
            w = width;
            h = height;
            mode = backdrop;
            on = lit;
            boolean night = backdrop == 2;
            int center = lit ? (night ? 0xfff2e4ba : 0xffffe5ae) : 0xffcc9457;
            int rim = lit ? (night ? 0xff425767 : 0xff934621) : 0xff371f1a;
            light = new RadialGradient(w*.49f, h*.46f, (float) Math.hypot(w,h)*.57f,
                    center, rim, Shader.TileMode.CLAMP);
            shade = new LinearGradient(0, 0, 0, h, new int[]{0x773c1d0e, 0x00ffffff,
                    0x05fff1be, 0x94401b07}, new float[]{0, .19f, .78f, 1}, Shader.TileMode.CLAMP);
            float scale = Math.max(w/(float)pictures.valley.getWidth(), h/(float)pictures.valley.getHeight());
            float extraX = pictures.valley.getWidth()*scale - w;
            float extraY = pictures.valley.getHeight()*scale - h;
            scene.set(-extraX*.42f, -extraY*.5f, w + extraX*.58f, h + extraY*.5f);
        }
        ink.setShader(light);
        ink.setAlpha(255);
        canvas.drawRect(0,0,w,h,ink);
        ink.setShader(null);
        if (mode != 1) {
            ink.setAlpha(lit ? (mode == 0 ? 91 : 43) : 66);
            canvas.drawBitmap(pictures.valley, null, scene, ink);
            ink.setAlpha(255);
        }
        ink.setShader(shade);
        canvas.drawRect(0,0,w,h,ink);
        ink.setShader(null);
        ink.setColor(0x90442312);
        ink.setStrokeWidth(Math.max(1f, h*.003f));
        canvas.drawLine(0, h*.922f, w, h*.922f, ink);
        ink.setColor(0xa6ffdc93);
        canvas.drawLine(0, h*.929f, w, h*.929f, ink);
    }

    /** x and y are the pivot on the screen. Positive rotation follows Android coordinates. */
    public void figure(Canvas canvas, String shape, String palette, float x, float y, float height,
                       boolean faceLeft, float angle, float raise, boolean rods, int opacity) {
        if (!ready()) return;
        boolean general = "warrior".equals(shape);
        boolean lady = "lady".equals(shape);
        Bitmap flat = lady ? pictures.lady : pictures.scholar;
        float width = general ? 451 : flat.getWidth();
        float nativeHeight = general ? 624 : flat.getHeight();
        float scale = height/nativeHeight;
        canvas.save();
        canvas.translate(x,y);
        canvas.rotate(angle);
        boolean mirror = faceLeft != (general || lady);
        canvas.scale(mirror ? -scale : scale, scale);
        canvas.translate(-width*.5f, -nativeHeight*.5f);
        if (general) pose.move(420f-raise*93f, 269f-raise*170f);
        if (rods) {
            ink.setColor(0xb3472918);
            ink.setStrokeWidth(nativeHeight*.006f);
            canvas.drawLine(width*.49f, nativeHeight*.35f, width*.42f, nativeHeight*2.4f, ink);
            float hand = general ? pose.rodX : width*(lady ? .09f : .93f);
            canvas.drawLine(hand, general ? pose.rodY : nativeHeight*(lady ? .51f : .58f),
                    hand+nativeHeight*.19f, nativeHeight*2.4f, ink);
        }
        ink.setColor(0xffffffff);
        ink.setAlpha(opacity);
        ink.setColorFilter(tint(palette, general));
        if (general) {
            limb(canvas, 0, 0, 0, 0, 0, 0);
            limb(canvas, 1, PuppetPose.SHOULDER_X, PuppetPose.SHOULDER_Y,
                    PuppetPose.SHOULDER_X, PuppetPose.SHOULDER_Y, pose.upperAngle);
            limb(canvas, 2, pose.elbowX, pose.elbowY, PuppetPose.ELBOW_X, PuppetPose.ELBOW_Y, pose.lowerAngle);
            limb(canvas, 3, pose.wristX, pose.wristY, PuppetPose.WRIST_X, PuppetPose.WRIST_Y, pose.handAngle);
        } else {
            canvas.drawBitmap(flat, 0, 0, ink);
        }
        ink.setColorFilter(null);
        ink.setAlpha(255);
        canvas.restore();
    }

    private void limb(Canvas c, int index, float x, float y, float px, float py, float angle) {
        c.save();
        c.translate(x, y);
        c.rotate(angle);
        c.translate(-px, -py);
        c.drawBitmap(pictures.general[index], null, photo, ink);
        c.restore();
    }
}
