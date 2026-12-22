package com.yingjian.feiyi.feature.craft;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import java.util.Random;

/** Draws the same cut paths as individual paper layers during a fold. */
final class PaperCutRenderer {
    private static final int GRAIN_SIZE = 384;
    private static final Bitmap GRAIN = makeGrain();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Shader grain = new BitmapShader(GRAIN, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    private final Shader paperLight = new LinearGradient(-.8f, -.85f, .9f, .95f,
            new int[] { 0x32ffcd9d, 0x00ffecce, 0x250e0100 }, null, Shader.TileMode.CLAMP);
    private final Shader windowLight = new RadialGradient(0, 0, 1.60f,
            new int[] { 0xffffdc91, 0xc4eea252, 0x00c1662f },
            new float[] {0f, .42f, 1f}, Shader.TileMode.CLAMP);
    private final Matrix transform = new Matrix();
    private final float[] bounds = { 0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f };
    private final float[] projected = new float[8];
    private final Path loosePaper = new Path();

    PaperCutRenderer() {
        Matrix grainScale = new Matrix();
        grainScale.setScale(2.2f / GRAIN_SIZE, 2.2f / GRAIN_SIZE);
        grainScale.postTranslate(-1.1f, -1.1f);
        grain.setLocalMatrix(grainScale);
        loosePaper.moveTo(-15f, -3f);
        loosePaper.quadTo(2f, -7f, 18f, -2f);
        loosePaper.quadTo(7f, 4f, -12f, 7f);
        loosePaper.close();
    }

    void air(Canvas canvas, float width, float height, float time) {
        for (int i = 0; i < 13; i++) {
            float phase = time * (2.3f + .11f * i) + i * 1.85f;
            float stream = (float) Math.sin(phase);
            float flip = (float) Math.cos(phase * 1.30f);
            float travel = (time * (.125f + i%5 * .022f) + i * .317f) % 1f;
            float x = width * (-.1f + 1.2f * travel + .052f * stream);
            float y = height * (i % 2 == 0 ? .81f + i * .006f : .22f - i * .008f)
                    + height * (.061f * flip + .03f * stream);
            canvas.save();
            canvas.translate(x, y);
            canvas.rotate(22f + 39f * stream + i * 29f);
            float scale = width / 580f;
            canvas.scale(scale, scale * (.23f + .77f * Math.abs(flip)));
            paint.setColor(0x78220500);
            canvas.translate(5f, 9f);
            canvas.drawPath(loosePaper, paint);
            canvas.translate(-5f, -9f);
            paint.setColor(flip > 0f ? 0xffb63828 : 0xffe87955);
            canvas.drawPath(loosePaper, paint);
            canvas.restore();
        }
        paint.setAlpha(255);
    }

    void backlight(Canvas canvas, Path opened, float progress, float time) {
        float amount = sharpen(Math.max(0f, (progress - .48f) / .52f));
        if (amount <= 0f) return;
        canvas.save();
        canvas.translate(-.13f + .08f * (float) Math.sin(time * .47f), -.15f);
        canvas.scale(1.12f, .96f);
        paint.setShader(windowLight);
        paint.setAlpha((int) (205 * amount));
        canvas.drawCircle(0f, 0f, 1.60f, paint);
        paint.setShader(null);
        canvas.restore();
        canvas.save();
        canvas.translate(.14f + .08f*(float)Math.sin(time*.47f), .16f + .04f*(float)Math.cos(time*.52f));
        canvas.skew(.09f, -.03f);
        canvas.scale(1.07f, 1.05f);
        paint.setColor(0x30180300);
        paint.setAlpha((int) (102 * amount));
        canvas.drawPath(opened, paint);
        canvas.restore();
        paint.setAlpha(255);
    }

    void sheet(Canvas canvas, Path folded, Path opened, float progress, boolean guides, boolean freshSheet) {
        if (progress >= 1f) {
            shadow(canvas, opened, .014f, .021f);
            if (freshSheet) face(canvas, opened, 0);
            else {
                artwork(canvas, opened);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(.006f);
                paint.setColor(0x9fffaa73);
                canvas.drawPath(opened, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            return;
        }
        boolean second = progress >= .5f;
        float phase = second ? (progress - .5f) * 2f : progress * 2f;
        float angle = (float) Math.PI * sharpen(phase);
        float lift = (float) Math.sin(angle);
        stack(canvas, folded, progress == 0f ? 4 : 2);
        if (second) {
            canvas.save();
            canvas.scale(-1f, 1f);
            stack(canvas, folded, 2);
            canvas.restore();
            if (phase > 0f) {
                flap(canvas, folded, false, true, angle, lift);
                flap(canvas, folded, true, true, angle, lift);
            }
        } else if (progress > 0f) {
            flap(canvas, folded, false, false, angle, lift);
        } else if (guides) {
            crease(canvas, folded, true, false);
        }
    }

    void artwork(Canvas canvas, Path opened) {
        face(canvas, opened, 0);
        crease(canvas, opened, false, true);
    }

    void scrap(Canvas canvas, Path scrap, float centerX, float centerY, float progress) {
        canvas.save();
        canvas.translate(.36f * progress, .78f * progress * progress - .12f * (float) Math.sin(progress*6f));
        canvas.rotate(152f * progress, centerX, centerY);
        canvas.scale(1f, (float) Math.cos(progress * 6.3f), centerX, centerY);
        canvas.scale(1f - .20f * progress, 1f - .20f * progress, centerX, centerY);
        paint.setAlpha((int) (255 * (1f - progress * progress)));
        paint.setShader(grain);
        canvas.drawPath(scrap, paint);
        paint.setShader(null);
        paint.setAlpha(255);
        canvas.restore();
    }

    void scissors(Canvas canvas, float x, float y, float angle, float distance) {
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(angle);
        canvas.scale(.0022f, .0022f);
        canvas.translate(-55, 0);
        float gap = 3f + 9f * (.5f + .5f * (float) Math.sin(distance * 86));
        for (int side = -1; side <= 1; side += 2) {
            canvas.save();
            canvas.rotate(side * gap);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(8);
            paint.setColor(0x77150701);
            canvas.drawLine(-36, 4, 53, 4, paint);
            paint.setColor(0xff582612);
            canvas.drawLine(-36, 0, 5, 0, paint);
            canvas.drawOval(-69, -12, -35, 12, paint);
            paint.setColor(0xffda9848);
            paint.setStrokeWidth(4);
            canvas.drawOval(-69, -13, -35, 11, paint);
            canvas.drawLine(-35, -1, 0, -1, paint);
            paint.setColor(0xff879396);
            paint.setStrokeWidth(8);
            canvas.drawLine(-6, 0, 44, 0, paint);
            paint.setColor(0xfffff6d9);
            paint.setStrokeWidth(3);
            canvas.drawLine(0, -3, 55, 0, paint);
            canvas.restore();
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xff713916);
        canvas.drawCircle(0, 0, 6, paint);
        paint.setColor(0xffffd684);
        canvas.drawCircle(0, -1, 4, paint);
        canvas.restore();
    }

    private void stack(Canvas canvas, Path path, int layers) {
        shadow(canvas, path, .013f, .023f);
        for (int layer = layers - 1; layer > 0; layer--) {
            canvas.save();
            canvas.translate(.0038f * layer, .0055f * layer);
            paint.setColor(layer % 2 == 0 ? 0xffc75c4b : 0xff752019);
            canvas.drawPath(path, paint);
            canvas.restore();
        }
        face(canvas, path, 0);
    }

    private void flap(Canvas canvas, Path path, boolean left, boolean horizontal, float angle, float lift) {
        float cosine = (float) Math.cos(angle);
        if (Math.abs(cosine) < .005f) return;
        float axis = horizontal ? 0f : .5f;
        for (int i = 0; i < bounds.length; i += 2) {
            float x = left ? -bounds[i] : bounds[i];
            float y = bounds[i + 1];
            float distance = horizontal ? y : x;
            float perspective = 7.5f / (7.5f - distance * lift);
            projected[i] = horizontal ? x * perspective : x * cosine * perspective;
            projected[i + 1] = horizontal ? y * cosine * perspective : axis + (y - axis) * perspective;
        }
        if (!transform.setPolyToPoly(bounds, 0, projected, 0, 4)) return;
        canvas.save();
        canvas.translate(.039f * lift, .060f * lift);
        canvas.concat(transform);
        paint.setColor(0x2b372019);
        canvas.drawPath(path, paint);
        canvas.restore();
        canvas.save();
        canvas.concat(transform);
        face(canvas, path, (int) (38f * lift) + (cosine < 0f ? 8 : 0));
        canvas.restore();
    }

    private void face(Canvas canvas, Path path, int shade) {
        paint.setShader(grain);
        paint.setAlpha(255);
        canvas.drawPath(path, paint);
        paint.setShader(paperLight);
        canvas.drawPath(path, paint);
        paint.setShader(null);
        if (shade > 0) {
            paint.setColor(shade << 24 | 0x2c0d08);
            canvas.drawPath(path, paint);
        }
    }

    private void shadow(Canvas canvas, Path path, float x, float y) {
        for (int i = 4; i > 0; i--) {
            canvas.save();
            canvas.translate(x * i / 3f, y * i / 3f);
            paint.setColor((7 + (4 - i) * 8) << 24 | 0x573521);
            canvas.drawPath(path, paint);
            canvas.restore();
        }
    }

    private void crease(Canvas canvas, Path path, boolean folded, boolean bothSides) {
        canvas.save();
        canvas.clipPath(path);
        float start = bothSides ? -1f : 0f;
        float ridge = folded ? .017f : 0f;
        for (int i = -3; i <= 3; i++) {
            float offset = ridge + i * .0035f;
            int opacity = (4 - Math.abs(i)) * (folded ? 13 : 9);
            paint.setColor(opacity << 24 | (i <= 0 ? 0xffd0a5 : 0x53201b));
            paint.setStrokeWidth(.0035f);
            canvas.drawLine(start, offset, 1f, offset, paint);
            canvas.drawLine(offset, start, offset, 1f, paint);
        }
        canvas.restore();
    }

    private static float sharpen(float phase) {
        return phase * phase * (3f - 2f * phase);
    }

    private static Bitmap makeGrain() {
        Random random = new Random(1729);
        int cell = 48;
        int gridSize = GRAIN_SIZE / cell + 1;
        int[] clouds = new int[gridSize * gridSize];
        for (int i = 0; i < clouds.length; i++) clouds[i] = random.nextInt(23) - 11;
        int[] grain = new int[GRAIN_SIZE * GRAIN_SIZE];
        for (int y = 0; y < GRAIN_SIZE; y++) {
            float v = sharpen((y % cell) / (float) cell);
            for (int x = 0; x < GRAIN_SIZE; x++) {
                float u = sharpen((x % cell) / (float) cell);
                int corner = x / cell + y / cell * gridSize;
                float top = clouds[corner] * (1f - u) + clouds[corner + 1] * u;
                float bottom = clouds[corner + gridSize] * (1f - u) + clouds[corner + gridSize + 1] * u;
                int pigment = (int) (top * (1f - v) + bottom * v);
                int fiber = random.nextInt(23) - 11;
                grain[y * GRAIN_SIZE + x] = 0xff000000 | (174 + fiber + pigment) << 16
                        | (38 + fiber / 2 + pigment) << 8 | (32 + fiber / 2 + pigment);
            }
        }
        Bitmap texture = Bitmap.createBitmap(GRAIN_SIZE, GRAIN_SIZE, Bitmap.Config.ARGB_8888);
        texture.setPixels(grain, 0, GRAIN_SIZE, 0, 0, GRAIN_SIZE, GRAIN_SIZE);
        Canvas paper = new Canvas(texture);
        Paint thread = new Paint(Paint.ANTI_ALIAS_FLAG);
        thread.setStrokeWidth(.55f);
        for (int index = 0; index < 1600; index++) {
            float x = random.nextFloat() * GRAIN_SIZE;
            float y = random.nextFloat() * GRAIN_SIZE;
            thread.setColor(random.nextBoolean() ? 0x29ffb77d : 0x2639100a);
            paper.drawLine(x, y, x + 1f + random.nextFloat() * 5f, y + random.nextFloat() * 2f, thread);
        }
        return texture;
    }
}
