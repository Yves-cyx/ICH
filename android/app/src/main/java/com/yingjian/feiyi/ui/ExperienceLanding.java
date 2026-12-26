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
    private final Drawable illustration, porcelain, phoenix;
    private final Drawable landscapeShade = SceneBackdrop.statusShade();
    private final Rect leftPanel = new Rect(), rightPanel = new Rect();
    private int inset;
    private View header, hero, headline;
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
        porcelain = ContextCompat.getDrawable(context, R.drawable.folio_porcelain).mutate();
        phoenix = ContextCompat.getDrawable(context, R.drawable.folio_phoenix).mutate();
        setWillNotDraw(false);
    }

    @Override protected void onFinishInflate() {
        super.onFinishInflate();
        header = findViewById(R.id.folio_header);
        hero = findViewById(R.id.hero);
        headline = findViewById(R.id.headline);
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
        int indent = dp(29 * Math.min(1f, scale));
        headline.setPaddingRelative(indent, 0, dp(4), wide ? dp(9) : 0);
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
        measureLabel(workshop, rightPanel.width() - half, padding, textScale);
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
        fitArt(gallery, porcelain);
        fitArt(workshop, phoenix);
        shadeEdges(h);
    }

    private void fitArt(TextView label, Drawable art) {
        // Each square cutout includes a transparent margin. Reserve the caption's actual
        // height and, in landscape, the status bar before fitting the complete image.
        int gap = Math.min(dp(7), label.getHeight() / 35);
        int start = label.getTop() + (wide ? inset : 0) + gap;
        int end = label.getBottom() - label.getPaddingBottom() - label.getLayout().getHeight() - gap;
        int room = Math.max(0, end - start);
        int side = Math.min(label.getWidth(), room);
        int x = label.getLeft() + (label.getWidth() - side) / 2;
        int y = start + (room - side) * 4 / 5;
        art.setBounds(x, y, x + side, y + side);
    }

    private void shadeEdges(int h) {
        // Anchor both fades to the measured text so the bright sky and puppet rods stay
        // behind a wash even when the device uses larger type or a taller status bar.
        float stageHeight = Math.max(1, leftPanel.height());
        float headerEnd = Math.max(.08f, Math.min(.31f, header.getBottom() / stageHeight - .02f));
        float titleTop = Math.max(.55f, Math.min(.83f, (hero.getTop() + headline.getTop()) / stageHeight));
        int titleWash = night ? 0xea182427 : wide ? 0xc9f6e9da : 0xaaf6e9da;
        top = new LinearGradient(0, 0, 0, stageHeight,
                new int[]{0x910e0904, 0x871a0d04, 0, 0, titleWash, paper},
                new float[]{0, headerEnd, headerEnd + .13f, Math.max(.45f, titleTop - .18f), titleTop, 1},
                Shader.TileMode.CLAMP);
        if (night) return;
        bottom = new LinearGradient(0, rightPanel.top, 0, h,
                new int[]{paper, 0x00f6e9da, 0x00f6e9da, 0x72f6e9da, 0xfff3ebdf},
                new float[]{0, .165f, .73f, .883f, 1}, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawColor(paper);
        panel(canvas, leftPanel, 0f, .53f, top);
        // Only the unprinted paper beneath the two cropped motifs is needed for this panel.
        if (!night) panel(canvas, rightPanel, .85f, 1f, bottom);
        porcelain.draw(canvas);
        phoenix.draw(canvas);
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
        illustration.draw(canvas);
        wash.setShader(overlay);
        canvas.drawRect(panel, wash);
        canvas.restoreToCount(save);
    }
}
