package com.yingjian.feiyi.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.yingjian.feiyi.R;

/** The first page of the profile scales with the visible space above the tab bar. */
public final class ProfileFolio extends FrameLayout {
    private final float density;
    private final boolean night;
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mask = new Path();
    private final Drawable desk;
    private Drawable fabric;
    private ValueAnimator reveal;
    private float fraction;
    private int usable, inset, artHeight;
    private LinearGradient gradient;

    public ProfileFolio(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        desk = ContextCompat.getDrawable(context, R.drawable.ich_desk);
        setWillNotDraw(false);
    }

    void setTopInset(int top) { viewport(usable, top); }
    void setHeight(int height) { viewport(height, inset); }

    private void viewport(int height, int statusBar) {
        if (usable == height && inset == statusBar) return;
        usable = height;
        inset = statusBar;
        requestLayout();
    }

    void reveal(float end, boolean animate) {
        if (reveal != null) reveal.cancel();
        if (fabric == null) fabric = ContextCompat.getDrawable(getContext(), R.drawable.craft_dye_photo);
        if (animate) {
            reveal = ValueAnimator.ofFloat(fraction, end).setDuration(350);
            reveal.addUpdateListener(animation -> {
                fraction = (float) animation.getAnimatedValue();
                invalidate();
            });
            reveal.start();
        } else {
            fraction = end;
            invalidate();
        }
    }

    private int dp(float n) { return Math.round(n * density); }

    private void box(int id, int left, int top, int w, int h) {
        View child = findViewById(id);
        LayoutParams lp = (LayoutParams) child.getLayoutParams();
        lp.leftMargin = left;
        lp.topMargin = top;
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.width = w;
        lp.height = h;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int body = Math.min(width, dp(545));
        int left = (width - body) / 2;
        float type = Math.min(getResources().getConfiguration().fontScale, 1.5f);
        int h = Math.max(Math.max(usable, dp(598) + inset), Math.round(body * 1.60f));
        h = Math.max(h, dp(550 * type) + inset);
        int side = Math.round(body * .06f), space = body - side * 2;
        int avatar = Math.min(Math.round(body * .214f), Math.round(h * .118f));
        int strip = Math.round(h * .116f);
        int pieces = Math.min((space - dp(14)) / 3, Math.round(h * .158f));
        artHeight = Math.round(h * .44f);
        box(R.id.folio_header, left, inset, body, dp(55));
        box(R.id.identity, left + side, Math.round(h * .408f) - avatar / 2, space, avatar);
        View circle = findViewById(R.id.avatar_action);
        circle.getLayoutParams().width = avatar;
        circle.getLayoutParams().height = avatar;
        ((TextView) findViewById(R.id.name)).setMaxWidth(space - avatar - dp(64));
        box(R.id.numbers, left + side / 2, Math.round(h * .474f), body - side, Math.round(h * .093f));
        box(R.id.passport, left + side, Math.round(h * .562f), space, Math.max(dp(44), Math.round(h * .068f)));
        box(R.id.stamp_strip, left + side, Math.round(h * .628f), space, strip);
        box(R.id.work_heading, left + side, Math.round(h * .747f), space, Math.max(dp(44), Math.round(h * .068f)));
        box(R.id.work_strip, left + (body - 3 * pieces - dp(14)) / 2,
                Math.round(h * .816f), pieces * 3 + dp(14), pieces);
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        int paper = getContext().getColor(R.color.folio_paper);
        gradient = new LinearGradient(0, 0, 0, artHeight,
                new int[]{0x8b0d0b07, 0x4d120904, 0x00120904, 0x00120904,
                        night ? 0xd9182427 : 0xc0f6e9da, paper},
                new float[]{0, .16f, .36f, .63f, .895f, 1}, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth();
        desk.setBounds(0, 0, w, artHeight);
        desk.draw(canvas);
        if (fraction > 0 && fabric != null) {
            int save = canvas.save();
            mask.rewind();
            mask.addCircle(w * .77f, artHeight, fraction * (float) Math.hypot(w, artHeight), Path.Direction.CW);
            canvas.clipPath(mask);
            fabric.setBounds(0, 0, w, artHeight);
            fabric.draw(canvas);
            canvas.restoreToCount(save);
        }
        shade.setShader(gradient);
        canvas.drawRect(0, 0, w, artHeight, shade);
    }
}
