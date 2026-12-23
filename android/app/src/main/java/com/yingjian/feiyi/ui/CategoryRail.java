package com.yingjian.feiyi.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import com.yingjian.feiyi.R;

/** One small registration mark follows the active catalog category. */
public final class CategoryRail extends LinearLayout {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final PathInterpolator easing = new PathInterpolator(.25f, .1f, .2f, 1f);
    private ValueAnimator slide;
    private float x;
    private View selected;

    public CategoryRail(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        ink.setColor(context.getColor(R.color.edition_accent));
    }

    private static float center(View child) {
        return (child.getLeft() + child.getRight()) * .5f;
    }

    void mark(View label) {
        if (label == selected) return;
        if (slide != null) slide.cancel();
        boolean move = selected != null && label.isLaidOut() && isShown();
        selected = label;
        if (!move) {
            x = center(label);
            invalidate();
            return;
        }
        slide = ValueAnimator.ofFloat(x, center(label));
        slide.setDuration(220);
        slide.setInterpolator(easing);
        slide.addUpdateListener(animation -> {
            x = (float) animation.getAnimatedValue();
            invalidate();
        });
        slide.start();
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (selected != null && (changed || slide == null || !slide.isRunning())) {
            if (slide != null) slide.cancel();
            x = center(selected);
        }
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (selected != null) canvas.drawCircle(x, getHeight() - 9 * density, 2 * density, ink);
    }

    @Override protected void onDetachedFromWindow() {
        if (slide != null) slide.cancel();
        super.onDetachedFromWindow();
    }
}
