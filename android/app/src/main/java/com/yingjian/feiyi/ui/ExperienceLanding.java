package com.yingjian.feiyi.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.yingjian.feiyi.R;

/** The artwork and its three actions share the same measured edges, including in split-screen. */
public final class ExperienceLanding extends FrameLayout {
    private final float density;
    private final boolean night;
    private final int paper;
    private final Paint wash = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable illustration;
    private final Drawable landscapeShade = SceneBackdrop.statusShade();
    private final android.graphics.ColorMatrixColorFilter dusk = new android.graphics.ColorMatrixColorFilter(
            new float[] {
                    .92f, 0, .05f, 0, 36, 0, .95f, .12f, 0, 18, 0, 0, 1.04f, 0, 17,
                    -.85f, -3f, -.55f, 1, 760
            });
    private final Rect leftPanel = new Rect(), rightPanel = new Rect();
    private int inset;
    private View header, hero;
    private TextView gallery, workshop, name, enter, genre, episode;
    private boolean wide;
    private LinearGradient top, bottom;

    public ExperienceLanding(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        paper = context.getColor(R.color.folio_paper);
        illustration = ContextCompat.getDrawable(context, R.drawable.ich_theater).mutate();
        setWillNotDraw(false);
    }

    @Override protected void onFinishInflate() {
        super.onFinishInflate();
        header = findViewById(R.id.folio_header);
        hero = findViewById(R.id.hero);
        name = findViewById(R.id.stage_name);
        genre = findViewById(R.id.stage_genre);
        episode = findViewById(R.id.stage_episode);
        enter = findViewById(R.id.enter);
        gallery = findViewById(R.id.open_gallery);
        workshop = findViewById(R.id.open_workshop);
        addArrow(gallery);
        addArrow(workshop);
    }

    private void addArrow(TextView field) {
        SpannableString title = new SpannableString(field.getText() + "  ");
        var arrow = ContextCompat.getDrawable(getContext(), R.drawable.folio_arrow);
        arrow.setBounds(0, 0, dp(17), dp(17));
        title.setSpan(new ImageSpan(arrow, ImageSpan.ALIGN_BASELINE), title.length() - 1, title.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        field.setText(title);
    }

    void setTopInset(int top) {
        if (inset != top) { inset = top; requestLayout(); }
    }

    private int dp(float size) { return Math.round(size * density); }
    private static int exact(int size) { return MeasureSpec.makeMeasureSpec(Math.max(0, size), MeasureSpec.EXACTLY); }

    @Override protected void onMeasure(int width, int height) {
        int w = MeasureSpec.getSize(width);
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        int min = dp(landscape ? 205 : 415) + inset;
        int h = Math.max(min, MeasureSpec.getSize(height));
        wide = w > h * 1.06f;
        int stageW = wide ? Math.round(Math.max(w * .45f, Math.min(w * .53f, h * 1.04f))) : w;
        int stageH = wide ? h : Math.round(h * .61f);
        leftPanel.set(0, 0, stageW, stageH);
        rightPanel.set(wide ? stageW : 0, wide ? 0 : stageH, w, h);
        int head = Math.min(inset + dp(55), Math.round(stageH * .36f));
        header.measure(exact(stageW), exact(head - inset));
        float scale = Math.min(1.08f, Math.min(stageW / (390f * density), stageH / (327f * density)));
        scale = Math.max(.69f, scale);
        float textScale = Math.max(1, getResources().getConfiguration().fontScale);
        android.widget.LinearLayout titleBlock = findViewById(R.id.headline);
        int indent = dp(29 * Math.min(1f, scale));
        titleBlock.setPaddingRelative(indent, 0, dp(4), wide ? dp(9) : 0);
        float caption = Math.min(16, 16 * scale / textScale);
        genre.setTextSize(caption);
        episode.setTextSize(caption);
        name.setTextSize(Math.min(39, 37 * scale / textScale));
        enter.setTextSize(19 * scale / textScale);
        var params = (LayoutParams) enter.getLayoutParams();
        params.width = dp(142 * scale);
        params.height = dp(56 * scale);
        params.setMarginEnd(dp(19 * scale));
        hero.measure(exact(stageW), exact(stageH - head));
        int half = rightPanel.width() / 2;
        int padding = Math.round(rightPanel.height() * .077f);
        measureLabel(gallery, half, padding, textScale);
        measureLabel(workshop, half, padding, textScale);
        setMeasuredDimension(w, h);
    }

    private void measureLabel(TextView label, int half, int padding, float textScale) {
        label.setPadding(0, 0, 0, padding);
        label.setTextSize(Math.max(14f / textScale, Math.min(20.5f, 20 * half / dp(194) / textScale)));
        label.measure(exact(half), exact(rightPanel.height()));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l, h = b - t;
        int head = inset + header.getMeasuredHeight();
        header.layout(0, inset, leftPanel.width(), head);
        hero.layout(0, head, leftPanel.width(), leftPanel.height());
        gallery.layout(rightPanel.left, rightPanel.top, rightPanel.centerX(), h);
        workshop.layout(rightPanel.centerX(), rightPanel.top, w, h);
        if (changed || top == null) shadeEdges(h);
    }

    private void shadeEdges(int h) {
        int titleWash = night ? 0xec182427 : 0xe6f6e9da;
        top = new LinearGradient(0, 0, 0, Math.max(1, leftPanel.bottom),
                new int[]{0x850e0904, 0x460f0802, 0x00000000, 0x00000000,
                        wide ? titleWash : night ? 0xee182427 : 0x28f6e9da, paper},
                new float[]{0, .135f, .34f, wide ? .47f : .54f, wide ? .72f : .80f, 1}, Shader.TileMode.CLAMP);
        bottom = new LinearGradient(0, rightPanel.top, 0, h,
                new int[]{paper, night ? 0x07182427 : 0x00f6e9da, night ? 0x07182427 : 0x00f6e9da,
                        night ? paper : 0x72f6e9da, night ? paper : 0xfff3ebdf},
                new float[]{0, .165f, .73f, .883f, 1}, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawColor(paper);
        panel(canvas, leftPanel, 0f, .53f, top);
        panel(canvas, rightPanel, .54f, .90f, bottom);
        if (wide && !night) {
            landscapeShade.setBounds(rightPanel.left, 0, getWidth(), Math.round(inset * 1.45f));
            landscapeShade.draw(canvas);
        }
    }

    private void panel(Canvas canvas, Rect panel, float from, float to, LinearGradient overlay) {
        int save = canvas.save();
        canvas.clipRect(panel);
        int w = panel.width(), h = Math.round(panel.height() / (to - from));
        int y = panel.top - Math.round(h * from);
        if (panel == leftPanel && wide) {
            // Crop at the feather tips and hem instead of compressing the face in landscape.
            int natural = Math.round(w * illustration.getIntrinsicHeight() / (float) illustration.getIntrinsicWidth());
            y -= Math.round(Math.max(0, natural - h) * (to - from) * .32f);
            h = Math.max(h, natural);
        }
        illustration.setBounds(panel.left, y, panel.left + w, y + h);
        if (night) illustration.setColorFilter(panel == rightPanel ? dusk : null);
        illustration.draw(canvas);
        wash.setShader(overlay);
        canvas.drawRect(panel, wash);
        canvas.restoreToCount(save);
    }
}
