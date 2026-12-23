package com.yingjian.feiyi.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import androidx.core.graphics.ColorUtils;
import com.yingjian.feiyi.R;

/** A single image behind the content, inset areas and navigation. */
public final class SceneBackdrop extends View {
    enum Page { COURT, WATER, TABLE, PLAIN, FOLIO }

    static android.graphics.drawable.GradientDrawable statusShade() {
        return new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xca1a1710, 0x991a1710, 0x001a1710});
    }
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Rect source = new Rect(), frame = new Rect();
    private final Path reveal = new Path();
    private final boolean night, twoColumns;
    private Bitmap panels, textile, paper;
    private LinearGradient light, shelf;
    private Page page = Page.PLAIN;
    private boolean reading, compact;
    private float amount;
    private ValueAnimator animation;

    public SceneBackdrop(Context context, AttributeSet attrs) {
        super(context, attrs);
        twoColumns = getResources().getBoolean(R.bool.ich_two_columns);
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    void show(Page next, boolean textFirst) {
        if (animation != null) animation.cancel();
        amount = 0;
        page = next;
        reading = textFirst;
        if (next != Page.PLAIN && next != Page.FOLIO && panels == null)
            panels = BitmapFactory.decodeResource(getResources(), R.drawable.ich_scenes);
        if (next == Page.FOLIO && !night && paper == null)
            paper = BitmapFactory.decodeResource(getResources(), R.drawable.craft_type_paper);
        updateLight();
        invalidate();
    }

    void reveal(float value, boolean animate) {
        if (animation != null) animation.cancel();
        if (value > 0 && textile == null)
            textile = BitmapFactory.decodeResource(getResources(), R.drawable.craft_dye_photo);
        if (!animate) {
            amount = value;
            invalidate();
            return;
        }
        animation = ValueAnimator.ofFloat(amount, value);
        animation.setDuration(320);
        animation.addUpdateListener(a -> { amount = (float) a.getAnimatedValue(); invalidate(); });
        animation.start();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) { updateLight(); }

    void compact(boolean value) {
        if (compact == value) return;
        compact = value;
        updateLight();
        invalidate();
    }

    private void updateLight() {
        if (getHeight() == 0 || page == Page.PLAIN || page == Page.FOLIO) return;
        int base = night ? 0xff12242b : switch (page) {
            case WATER -> 0xffdfedf3;
            case TABLE -> 0xfff7f6f0;
            default -> 0xfffaf4e8;
        };
        shelf = null;
        if (reading) {
            light = new LinearGradient(0, 0, 0, getHeight(),
                    new int[]{compact ? ColorUtils.setAlphaComponent(base, 210) : 0xa00a0f13,
                            ColorUtils.setAlphaComponent(base, compact ? 223 : 14),
                            ColorUtils.setAlphaComponent(base, 225), ColorUtils.setAlphaComponent(base, 241),
                            ColorUtils.setAlphaComponent(base, 224)},
                    new float[]{0, .115f, .233f, .49f, 1}, Shader.TileMode.CLAMP);
            return;
        }
        if (twoColumns) {
            // Keep the left-hand subject visible, with a paper wash behind the text and navigation.
            int translucent = ColorUtils.setAlphaComponent(base, 221);
            light = new LinearGradient(0, 0, getWidth(), 0,
                    new int[]{0x66040e14, 0x54040e14, translucent, base},
                    new float[]{0, .35f, .465f, .59f}, Shader.TileMode.CLAMP);
            shelf = new LinearGradient(0, 0, 0, getHeight(),
                    new int[]{0xb9061118, 0x8c061118, 0, 0, translucent, base},
                    new float[]{0, .047f, .162f, .678f, .846f, 1}, Shader.TileMode.CLAMP);
            return;
        }
        boolean shortScreen = getHeight() < getWidth() * 1.4f;
        boolean small = getResources().getDimensionPixelSize(R.dimen.ich_scene_reserve) > 0;
        boolean court = page == Page.COURT;
        int shadow = court ? 0x9b101914 : 0x00051118;
        light = new LinearGradient(0, 0, 0, getHeight(),
                new int[]{0xc0091014,0x70081014,0x00081014,shadow,
                        ColorUtils.setAlphaComponent(base, 134),ColorUtils.setAlphaComponent(base, night ? 239 : 221),
                        ColorUtils.setAlphaComponent(base, night ? 228 : 201),ColorUtils.setAlphaComponent(base,224)},
                shortScreen ? new float[]{0,.11f,.22f,.30f,.39f,.51f,.84f,1}
                        : small ? new float[]{0,.09f,.29f,.418f,.48f,.549f,.83f,1}
                        : new float[]{0,.09f,.32f,.455f,.55f,.636f,.83f,1},
                Shader.TileMode.CLAMP);
    }

    private void drawPanel(Canvas canvas, Bitmap bitmap, int col, int count) {
        int w = getWidth(), h = getHeight();
        boolean wide = twoColumns && !reading && page != Page.FOLIO;
        if (wide) w = Math.round(w * .60f);
        int start = bitmap.getWidth() * col / count + 2;
        int end = bitmap.getWidth() * (col + 1) / count - 2;
        int width = end - start, height = bitmap.getHeight();
        float ratio = Math.min(width / (float) w, height / (float) h);
        int sw = Math.round(w * ratio), sh = Math.round(h * ratio);
        int left = start + (width - sw) / 2;
        if (bitmap == panels && page == Page.WATER) left = Math.min(end - sw, left + 17);
        int top = wide ? Math.round((height - sh) * (page == Page.WATER ? .38f : .18f))
                : (height - sh) / 2;
        source.set(left, top, left + sw, top + sh);
        frame.set(0, 0, w, h);
        canvas.drawBitmap(bitmap, source, frame, paint);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (page == Page.FOLIO) {
            if (paper == null) canvas.drawColor(getContext().getColor(R.color.folio_paper));
            else {
                // A single translucent print surface continues underneath the gesture area.
                canvas.drawColor(0xfffcf4e8);
                paint.setAlpha(48);
                drawPanel(canvas, paper, 0, 1);
                paint.setAlpha(255);
            }
            return;
        }
        if (page == Page.PLAIN) {
            canvas.drawColor(getContext().getColor(R.color.edition_paper));
            return;
        }
        drawPanel(canvas, panels, page.ordinal(), 3);
        if (amount > 0 && textile != null) {
            canvas.save();
            reveal.rewind();
            float radius = (float) Math.hypot(getWidth(), getHeight()) * amount;
            reveal.addCircle(getWidth() * .73f, 0, radius, Path.Direction.CW);
            canvas.clipPath(reveal);
            drawPanel(canvas, textile, 0, 1);
            canvas.restore();
        }
        paint.setShader(light);
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        if (shelf != null) {
            paint.setShader(shelf);
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        }
        paint.setShader(null);
    }
}
