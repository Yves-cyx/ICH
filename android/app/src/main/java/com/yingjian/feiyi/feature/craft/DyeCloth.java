package com.yingjian.feiyi.feature.craft;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.yingjian.feiyi.R;

import java.util.List;
import java.util.Collections;

final class DyeCloth {
    static final int SIZE = 640;
    static final float KNOT_MARGIN = .075f;
    private static final int GATHER_SIZE = 152;
    private final float[] weave = new float[SIZE * SIZE];
    final Bitmap dryGather;
    final Bitmap wetGather;

    record Knot(float x, float y, boolean wide, int tension) {
        Knot(float x,float y,boolean wide) {this(x,y,wide,1);}
        float radius() {
            return (wide ? .155f : .096f) * (.84f + .16f*tension);
        }
    }

    DyeCloth(Resources resources) {
        Bitmap sample = BitmapFactory.decodeResource(resources, R.drawable.craft_dye_weave);
        int[] pixels = new int[SIZE * SIZE];
        sample.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE);
        sample.recycle();
        float sum = 0f;
        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            float luma = ((color >>> 16 & 255) * .299f + (color >>> 8 & 255) * .587f
                    + (color & 255) * .114f);
            weave[i] = luma;
            sum += luma;
        }
        float mean = sum / weave.length;
        for (int i = 0; i < weave.length; i++) {
            weave[i] = Math.max(-17f, Math.min(12f, (weave[i] - mean) * .77f));
        }
        dryGather = gatheredCloth(false);
        wetGather = gatheredCloth(true);
    }

    Bitmap render(List<Knot> knots) {
        return render(knots, knots.isEmpty() ? 0f : 1f);
    }

    Bitmap renderWetCloth() {
        return render(Collections.emptyList(), 1f);
    }

    private Bitmap render(List<Knot> knots, float depth) {
        return render(knots, depth, null);
    }

    Bitmap render(List<Knot> knots, float depth, DyeExposure exposure) {
        int resolution = knots.isEmpty() ? SIZE : 1080;
        boolean wet = depth > 0;
        int[] pixels = new int[resolution * resolution];
        // Compute the slow pleat field once on a coarser grid. The weave, edge
        // fibres and final PNG stay at native output resolution.
        DyeResist field = knots.isEmpty() ? null : new DyeResist(resolution/2);
        if (field != null) {
            for (Knot knot : knots) field.add(knot.x(),knot.y(),knot.radius(),knot.tension());
        }
        // Factor the textile mottling into column and row terms. This avoids
        // millions of trigonometric calls for a single sheet.
        double[] sx=new double[resolution],cx=new double[resolution];
        double[] cosX=new double[resolution],sinX=new double[resolution];
        for(int i=0;i<resolution;i++) {
            float u=(i+.5f)/resolution;
            sx[i]=Math.sin(u*13.5);
            cx[i]=Math.cos(u*8);
            cosX[i]=Math.cos(u*13.5);
            sinX[i]=Math.sin(u*8);
        }
        for (int row = 0; row < resolution; row++) {
            float v=(row+.5f)/resolution;
            double cosY=Math.cos(v*7), sy=Math.sin(v*7);
            double sinY=Math.sin(v*19), cy=Math.cos(v*19);
            float y = (row + .5f) / resolution;
            float strength = exposure == null ? 1 : exposure.strength(y);
            for (int col = 0; col < resolution; col++) {
                float x = (col + .5f) / resolution;
                int index = row * resolution + col;
                float edge = Math.min(Math.min(x, 1 - x), Math.min(y, 1 - y));
                float texture = weave[(row * SIZE / resolution)*SIZE + col*SIZE/resolution];
                float mottling = (float)(.028*(sx[col]*cosY+cosX[col]*sy)
                        + .024*(cy*cx[col]+sinY*sinX[col]));
                float stain = wet ? .93f + mottling : 0f;
                if (field != null) {
                    float resist = field.sample(col,row);
                    // Vary the dye front at thread scale without softening the cloth.
                    stain = Math.min(stain, clamp(resist + texture*.011f*resist*(1-resist)));
                }
                float density = clamp(stain - (wet ? texture * .0014f : 0f));
                if (wet && depth < 1f && exposure != null) density *= exposure.penetration(x, y, depth);
                int alpha = (int) (255 * clamp((edge * SIZE - 1.45f + texture * .055f) / 2.0f));
                pixels[index] = color(density * strength, texture, alpha);
            }
        }
        return Bitmap.createBitmap(pixels, resolution, resolution, Bitmap.Config.ARGB_8888);
    }

    private Bitmap gatheredCloth(boolean wet) {
        int[] pixels = new int[GATHER_SIZE * GATHER_SIZE];
        for (int row = 0; row < GATHER_SIZE; row++) {
            float y = (row + .5f) * 2f / GATHER_SIZE - 1f;
            for (int col = 0; col < GATHER_SIZE; col++) {
                float x = (col + .5f) * 2f / GATHER_SIZE - 1f;
                float r = (float) Math.sqrt(x * x + y * y);
                if (r >= 1f) continue;
                double direction = Math.atan2(y, x);
                float texture = weave[(174 + row * 2) * SIZE + 166 + col * 2];
                float rib = (float) (Math.cos(direction * 5 + 2.8 * r)
                        + .5 * Math.sin(direction * 8 - 4.1 * r));
                float ridge = rib * band(r, .47f, .48f) * (wet ? 9f : 19f);
                float shade = (wet ? 32f : 39f) * (-.47f * x - .80f * y) * (1f - r)
                        - (wet ? 18f : 25f) * band(r, .63f, .35f);
                float body = 1f - smooth((r - .62f) / .38f);
                pixels[row * GATHER_SIZE + col] = color(wet ? .87f + .05f * r : 0f,
                        texture + shade + ridge, Math.round(255 * body));
            }
        }
        return Bitmap.createBitmap(pixels, GATHER_SIZE, GATHER_SIZE, Bitmap.Config.ARGB_8888);
    }

    private static int color(float density, float texture, int alpha) {
        int red = channel(240 - 216 * density + texture);
        int green = channel(235 - 182 * density + texture);
        int blue = channel(221 - 133 * density + texture);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int channel(float value) {
        return Math.max(0, Math.min(255, Math.round(value)));
    }

    private static float band(float value, float center, float width) {
        return smooth(1f - Math.abs(value - center) / width);
    }

    private static float smooth(float value) {
        float t = clamp(value);
        return t*t*(3f-2f*t);
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
