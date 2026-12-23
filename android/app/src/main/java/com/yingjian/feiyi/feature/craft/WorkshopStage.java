package com.yingjian.feiyi.feature.craft;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.yingjian.feiyi.R;

/** The stage fills the background. Only the clear area between the controls receives gestures. */
public final class WorkshopStage extends LinearLayout {
    private View scene;
    private static final int GOLD = 0xffffdfa3;

    public WorkshopStage(Context context, AttributeSet attrs) {
        super(context,attrs);
        setBackgroundColor(0xff150f0c);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if(getContext() instanceof android.app.Activity owner) immersive(owner);
    }

    static void immersive(android.app.Activity owner) {
        android.view.Window window=owner.getWindow();
        window.setStatusBarColor(0xff140f0c);
        window.setNavigationBarColor(0xff140f0c);
        androidx.core.view.WindowInsetsControllerCompat bars =
                androidx.core.view.WindowCompat.getInsetsController(window,window.getDecorView());
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(false);
    }

    @Override protected void onFinishInflate() {
        super.onFinishInflate();
        MaterialToolbar bar = findViewById(R.id.toolbar);
        bar.setTitleTextColor(0xfffff3db);
        bar.setNavigationIconTint(GOLD);
        bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xec160f09,0xbb160f09,0x41160f09}));
        for(int i=0;i<getChildCount();i++) {
            View child = getChildAt(i);
            if(child instanceof PaperCutView || child instanceof WoodTypeView || child instanceof TieDyeView)
                scene = child;
        }
        View dock = getChildAt(getChildCount()-1);
        int tint = scene instanceof TieDyeView ? 0x071c28 : 0x1d120e;
        GradientDrawable panel = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xcd000000|tint,0xf6000000|tint});
        panel.setCornerRadius(dp(6));
        panel.setStroke(dp(1),0x59ebc681);
        dock.setBackground(panel);
        MarginLayoutParams margins = (MarginLayoutParams)dock.getLayoutParams();
        margins.setMargins(dp(12),0,dp(12),dp(12));
        dock.setPadding(dp(12),dp(10),dp(12),dp(9));
        style(dock);
        View reference = findViewById(R.id.reference);
        if(reference!=null) style(reference);
    }

    private int dp(float x) { return Math.round(x*getResources().getDisplayMetrics().density); }

    private void style(View v) {
        if(v instanceof ViewGroup g) {
            for (int i=0;i<g.getChildCount();i++) style(g.getChildAt(i));
        } else if(v instanceof MaterialButton b) {
            boolean main = v.getId()==R.id.fold || v.getId()==R.id.advance || v.getId()==R.id.type_advance;
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            b.setPadding(dp(4),0,dp(4),0);
            int id=b.getId();
            boolean tight=getResources().getConfiguration().screenWidthDp<370
                    || getResources().getConfiguration().fontScale>1.12f;
            int icon=id==R.id.hand_fold?R.drawable.ic_craft9_fold:
                    id==R.id.hand_cut?R.drawable.ic_craft9_cut:
                    id==R.id.reset_zoom?R.drawable.ic_craft9_fit:
                    id==R.id.undo?R.drawable.ic_craft9_undo:
                    id==R.id.save?R.drawable.ic_craft9_save:
                    id==R.id.tension?R.drawable.ic_craft9_knot:0;
            b.setIconSize(dp(18));
            b.setIconPadding(dp(5));
            b.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            if(icon!=0 && !tight)b.setIconResource(icon);
            if(id==R.id.advance || id==R.id.secondary || id==R.id.type_advance ||
                    id==R.id.type_secondary || id==R.id.type_edit){
                LayoutParams lp=(LayoutParams)b.getLayoutParams();
                lp.width=0;lp.weight=main?1.13f:1;
                if(!tight && main)b.setIconResource(id==R.id.advance?R.drawable.ic_craft9_water:R.drawable.ic_craft9_ink);
            }
            // Keep disabled labels legible against the scene. Dimming the entire button
            // as well as its label made the next step disappear on dark backgrounds.
            int[][] states = {{-android.R.attr.state_enabled}, {}};
            ColorStateList ink = new ColorStateList(states, new int[]{
                    main ? 0xff392b1f : 0xffbeb5a7, main ? 0xff351e0e : GOLD});
            b.setIconTint(ink);
            b.setTextColor(ink);
            b.setBackgroundTintList(new ColorStateList(states, new int[]{
                    main ? 0xffb7ac99 : 0x0fffeaca, main ? GOLD : 0x19ffedcb}));
            b.setCornerRadius(dp(4));
            b.setStrokeWidth(dp(1));
            b.setStrokeColor(ColorStateList.valueOf(main?0xfffff2cf:0x50dfbb7d));
            b.setTextSize(tight?13:14);
            b.setLetterSpacing(.012f);
        } else if(v instanceof TextView label) {
            boolean title = v.getId()==R.id.phase || v.getId()==R.id.type_phase;
            label.setTextColor(title ? GOLD : 0xfff3ead9);
            label.setTextSize(title ? 17 : 13);
            if(!(v instanceof RadioButton))label.setGravity(android.view.Gravity.CENTER);
            if(title) label.setTypeface(android.graphics.Typeface.SERIF);
            if(v instanceof RadioButton b) b.setButtonTintList(ColorStateList.valueOf(GOLD));
        }
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if(focus) invalidate();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        int save=canvas.save();
        canvas.translate(scene.getLeft(),scene.getTop());
        scene.draw(canvas);
        canvas.restoreToCount(save);
        super.dispatchDraw(canvas);
    }

    @Override protected boolean drawChild(Canvas canvas, View child, long time) {
        return child!=scene && super.drawChild(canvas,child,time);
    }
}
