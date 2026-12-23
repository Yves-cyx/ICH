package com.yingjian.feiyi.ui;

import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.databinding.PageProfileBinding;

/** Tap is equivalent to pulling the swatch. A short pull rolls back. */
final class ClothRibbon implements View.OnTouchListener {
    private final PageProfileBinding ui;
    private final ProfileFolio scene;
    private final float density;
    private final int slop;
    private boolean unfolded, dragging;
    private float start;

    @SuppressLint("ClickableViewAccessibility")
    ClothRibbon(PageProfileBinding ui, ProfileFolio scene) {
        this.ui = ui;
        this.scene = scene;
        density = ui.ribbon.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(ui.ribbon.getContext()).getScaledTouchSlop();
        ui.swatch.setClipToOutline(true);
        ui.ribbon.setOnClickListener(v -> toggle());
        ui.ribbon.setOnTouchListener(this);
    }

    private void toggle() {
        unfolded = !unfolded;
        ui.ribbon.setContentDescription(ui.ribbon.getResources().getString(
                unfolded ? R.string.ich_profile_fold : R.string.ich_profile_unfold));
        ui.pull.setText(unfolded ? R.string.ich_profile_fold_vertical : R.string.ich_profile_unfold_vertical);
        ui.pull.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0,
                unfolded ? R.drawable.ich_profile_up : R.drawable.ich_profile_down);
        ui.swatch.setScaleY(unfolded ? .8f : 1);
        scene.reveal(unfolded ? 1 : 0, true);
        ui.getRoot().smoothScrollTo(0, 0);
    }

    @Override public boolean onTouch(View v, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                start = event.getRawY();
                dragging = false;
            }
            case MotionEvent.ACTION_MOVE -> {
                float dy = event.getRawY() - start;
                if (Math.abs(dy) > slop) dragging = true;
                if (dragging) {
                    float progress = Math.max(0, Math.min(1, (unfolded ? 1 : 0) + dy / (120 * density)));
                    scene.reveal(progress, false);
                    ui.swatch.setTranslationY(Math.max(-23 * density, Math.min(23 * density, dy * .45f)));
                }
            }
            case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                v.getParent().requestDisallowInterceptTouchEvent(false);
                ui.swatch.animate().translationY(0).setDuration(160).start();
                float distance = (event.getRawY() - start) * (unfolded ? -1 : 1);
                if (event.getActionMasked() == MotionEvent.ACTION_UP && (!dragging || distance >= 24 * density)) {
                    v.performClick();
                } else scene.reveal(unfolded ? 1 : 0, true);
            }
        }
        return true;
    }
}
