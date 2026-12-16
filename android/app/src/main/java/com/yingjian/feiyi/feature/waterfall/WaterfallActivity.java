package com.yingjian.feiyi.feature.waterfall;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.yingjian.feiyi.R;

public final class WaterfallActivity extends AppCompatActivity implements HandCamera.Output {
    private final CurtainStory story = new CurtainStory();
    private WaterfallStage stage;
    private HandCamera camera;
    private TextView hint;
    private Button action;
    private boolean wantsCamera, started, repeatWithCamera;
    private int note, previousHint;
    private final ActivityResultLauncher<String> permission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), ok -> {
                if (ok) {
                    wantsCamera = true;
                    if (started) startCamera();
                } else {
                    note = R.string.waterfall_denied;
                    wantsCamera = false;
                    updateControls();
                }
            });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        if (android.os.Build.VERSION.SDK_INT>=28) {
            var attrs=getWindow().getAttributes();
            attrs.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(attrs);
        }
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff14161b));
        if (state != null) {
            story.restore(CurtainStory.Act.values()[state.getInt("act")], SystemClock.uptimeMillis());
            wantsCamera = state.getBoolean("hands");
        }
        FrameLayout root = new FrameLayout(this);
        stage = new WaterfallStage(this, story, this::updateControls);
        root.addView(stage);
        Button back = button(false);
        back.setText("‹");
        back.setTextSize(32);
        back.setContentDescription(getString(R.string.waterfall_leave));
        back.setOnClickListener(v -> finish());
        root.addView(back, at(48, 48, Gravity.START | Gravity.TOP, 12, 8));
        TextView title = new TextView(this);
        title.setText(R.string.waterfall_title);
        title.setTextSize(18);
        title.setTextColor(0xffffe0a0);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        title.setLetterSpacing(.10f);
        title.setGravity(Gravity.CENTER);
        title.setShadowLayer(dp(3), 0, 1, Color.BLACK);
        root.addView(title, at(-2, 48, Gravity.START | Gravity.TOP, 70, 8));
        action = button(true);
        action.setOnClickListener(v -> act());
        root.addView(action, at(-2, 48, Gravity.TOP | Gravity.END, 18, 8));
        hint = new TextView(this);
        hint.setTextColor(0xfffff2d1);
        hint.setTextSize(16);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(18), 0, dp(18), 0);
        hint.setShadowLayer(dp(4), 0, 1, Color.BLACK);
        hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(hint, at(-1, 48, Gravity.BOTTOM, 0, 4));
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            var safe=insets.getInsets(WindowInsetsCompat.Type.displayCutout());
            stage.setPanelInsets(safe.left,safe.bottom);
            back.setTranslationX(safe.left);
            title.setTranslationX(safe.left);
            action.setTranslationX(-safe.right);
            return insets;
        });
        setContentView(root);
        var bars = WindowCompat.getInsetsController(getWindow(), root);
        bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsetsCompat.Type.systemBars());
        note = state == null ? R.string.waterfall_camera : 0;
        updateControls();
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private FrameLayout.LayoutParams at(int w, int h, int gravity, int x, int y) {
        var p = new FrameLayout.LayoutParams(w < 0 ? w : dp(w), dp(h), gravity);
        p.setMargins(dp(x), dp(y), dp(x), dp(y));
        return p;
    }

    private Button button(boolean primary) {
        Button b = new Button(this);
        GradientDrawable surface = new GradientDrawable();
        surface.setCornerRadius(dp(24));
        surface.setColor(primary ? 0xee8c2e1b : 0x66201613);
        surface.setStroke(dp(1), 0x99fbd690);
        b.setBackground(surface);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(primary ? dp(18) : 0, 0, primary ? dp(18) : 0, 0);
        b.setTextColor(0xffffecc7);
        b.setTextSize(15);
        return b;
    }

    private void act() {
        note = 0;
        if (story.act == CurtainStory.Act.FINALE) {
            story.reset();
            stage.reset();
            if (repeatWithCamera && checkSelfPermission(Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED) {
                wantsCamera = true;
                startCamera();
            }
        } else if (wantsCamera) {
            stopCamera();
            wantsCamera = false;
        } else if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            wantsCamera = true;
            startCamera();
        } else {
            permission.launch(Manifest.permission.CAMERA);
        }
        updateControls();
    }

    private void startCamera() {
        if (camera != null || !started) return;
        stage.camera(true);
        note = R.string.waterfall_wait;
        camera = new HandCamera(this, this);
        camera.start();
        // CameraX may retry device enumeration before it opens the first stream.
        stage.postDelayed(timeout, 18000);
        updateControls();
    }

    private final Runnable timeout = () -> { if (camera != null) failed(); };

    private void stopCamera() {
        stage.removeCallbacks(timeout);
        if (camera != null) camera.close();
        camera = null;
        stage.camera(false);
    }

    @Override public void hands(TrackedHand a, TrackedHand b, long time) {
        stage.removeCallbacks(timeout);
        note = 0;
        stage.observe(a, b, time);
    }

    @Override public void failed() {
        wantsCamera = false;
        stopCamera();
        note = R.string.waterfall_failed;
        updateControls();
    }

    private void updateControls() {
        boolean done = story.act == CurtainStory.Act.FINALE;
        if (!done) repeatWithCamera = false;
        if (done && camera != null) {
            repeatWithCamera = true;
            stopCamera();
            wantsCamera = false;
        }
        if (stage.touched()) note = 0;
        int next = done ? R.string.waterfall_finish : note != 0 ? note : stage.hint();
        if (next != previousHint) {
            hint.setText(next);
            previousHint = next;
        }
        int label = done ? R.string.waterfall_again :
                wantsCamera ? R.string.waterfall_off : R.string.waterfall_start;
        if (!getString(label).contentEquals(action.getText())) action.setText(label);
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        if (wantsCamera) {
            if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                startCamera();
            } else {
                wantsCamera = false;
                note = R.string.waterfall_denied;
                updateControls();
            }
        }
    }

    @Override protected void onStop() {
        started = false;
        stopCamera();
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("act", story.act.ordinal());
        out.putBoolean("hands", wantsCamera);
        super.onSaveInstanceState(out);
    }
}
