package com.yingjian.feiyi.feature.waterfall;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.databinding.WaterfallLessonBinding;
import java.io.File;

public final class WaterfallActivity extends AppCompatActivity implements HandCamera.Output {
    // Keep the play and its recording on the same clock across configuration changes.
    // Never retain a camera, view or sound player here.
    public static final class Performance extends ViewModel {
        final CurtainStory story = new CurtainStory();
        final PuppetRig.Controls controls = new PuppetRig.Controls();
        final CurtainFlow flow = new CurtainFlow();
        final StageRecording take = new StageRecording();
        final StageExport export = new StageExport();
        @Override protected void onCleared() { export.close(); }
        float time;
        boolean initialized;
    }

    private CurtainStory story;
    private WaterfallStage stage;
    private StageAudio audio;
    private HandCamera camera;
    private TextView hint, title, replay;
    private LinearLayout footer, movieBar;
    private TextView save, share;
    private ImageButton sound;
    private StageRecording take;
    private StageExport export;
    private boolean resumed;
    private View divider, movieDivider;
    private Button action,back;
    private WaterfallLessonBinding reading;
    private ShadowLesson lesson;
    private final OnBackPressedCallback returnToCurtain = new OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() {
            if (stage.isReplaying()) stage.exitReplay();
            else if (export.publishing()) {
                Toast.makeText(WaterfallActivity.this, R.string.waterfall_saving, Toast.LENGTH_SHORT).show();
            } else if (export.busy()) export.cancel();
            else if (take.offerMovie()) {
                take.dismissMovie();
                updateControls();
            } else showLesson(null);
        }
    };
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

    private final ActivityResultLauncher<String> storage = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (!take.offerMovie()) return;
                if (granted) export.start(getApplicationContext(), take, audio.enabled(), true);
                else Toast.makeText(this, R.string.waterfall_save_denied, Toast.LENGTH_SHORT).show();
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
        Performance performance = new ViewModelProvider(this).get(Performance.class);
        story = performance.story;
        take = performance.take;
        export = performance.export;
        if (state != null) {
            if (!performance.initialized) {
                story.restore(CurtainStory.Act.values()[state.getInt("act")], SystemClock.uptimeMillis());
                story.callingSide=state.getInt("callingSide",1);
            }
            wantsCamera = state.getBoolean("hands");
            repeatWithCamera = state.getBoolean("repeatWithCamera");
        }
        performance.initialized = true;
        FrameLayout root = new FrameLayout(this);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        var settings = getPreferences(MODE_PRIVATE);
        audio = new StageAudio(this, settings.getBoolean("sound", true));
        stage = new WaterfallStage(this, performance, this::updateControls, audio);
        root.addView(stage);
        reading = WaterfallLessonBinding.inflate(getLayoutInflater(), root, true);
        androidx.core.view.ViewCompat.setAccessibilityHeading(reading.lessonTitle, true);
        getOnBackPressedDispatcher().addCallback(this, returnToCurtain);
        back = button(false);
        back.setText("‹");
        back.setTextSize(32);
        back.setContentDescription(getString(R.string.waterfall_leave));
        back.setOnClickListener(v -> {
            if (returnToCurtain.isEnabled()) returnToCurtain.handleOnBackPressed();
            else finish();
        });
        root.addView(back, at(48, 48, Gravity.START | Gravity.TOP, 12, 8));
        title = new TextView(this);
        title.setText(R.string.waterfall_title);
        title.setTextSize(18);
        title.setTextColor(0xffffe0a0);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        title.setLetterSpacing(.10f);
        title.setGravity(Gravity.CENTER);
        title.setShadowLayer(dp(3), 0, 1, Color.BLACK);
        root.addView(title, at(-2, 48, Gravity.START | Gravity.TOP, 70, 8));
        LinearLayout tools = new LinearLayout(this);
        sound = new ImageButton(this);
        sound.setBackground(surface(false));
        sound.setPadding(0, 0, 0, 0);
        updateSoundIcon(sound);
        sound.setOnClickListener(v -> {
            audio.setEnabled(!audio.enabled());
            settings.edit().putBoolean("sound", audio.enabled()).apply();
            updateSoundIcon(sound);
            if (take.offerMovie() || stage.isReplaying()) updateControls();
        });
        tools.addView(sound, dp(48), dp(48));
        action = button(true);
        action.setOnClickListener(v -> act());
        var layout = new LinearLayout.LayoutParams(-2, dp(48));
        layout.setMarginStart(dp(8));
        tools.addView(action, layout);
        root.addView(tools, at(-2, 48, Gravity.TOP | Gravity.END, 18, 8));
        footer = new LinearLayout(this);
        footer.setGravity(Gravity.CENTER);
        replay = footerText();
        replay.setText(R.string.waterfall_replay);
        replay.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.waterfall_play, 0, 0, 0);
        replay.setOnClickListener(v -> stage.startReplay());
        footer.addView(replay, -2, dp(48));
        divider = new View(this);
        divider.setBackgroundColor(0x88ffdc95);
        footer.addView(divider, dp(1), dp(15));
        hint = footerText();
        hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        hint.setOnClickListener(v -> {
            if (stage.lessonAvailable()) showLesson(lesson == null ? ShadowLesson.RODS : lesson.next());
        });
        footer.addView(hint, -2, dp(48));
        root.addView(footer, at(-2, 48, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 4));
        movieBar = new LinearLayout(this);
        movieBar.setGravity(Gravity.CENTER);
        save = footerText();
        save.setOnClickListener(v -> saveMovie());
        movieBar.addView(save, -2, dp(48));
        movieDivider = new View(this);
        movieDivider.setBackgroundColor(0x88ffdc95);
        movieBar.addView(movieDivider, dp(1), dp(15));
        share = footerText();
        share.setOnClickListener(v -> {
            if (export.busy()) export.cancel();
            else export.start(getApplicationContext(), take, audio.enabled(), false);
        });
        movieBar.addView(share, -2, dp(48));
        root.addView(movieBar, at(-2, 48, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 4));
        export.progress.observe(this, progress -> {
            stage.exporting(export.busy());
            updateControls();
            deliverMovie();
        });
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            var safe=insets.getInsets(WindowInsetsCompat.Type.displayCutout());
            stage.setPanelInsets(safe.left,safe.bottom);
            back.setTranslationX(safe.left);
            title.setTranslationX(safe.left);
            tools.setTranslationX(-safe.right);
            reading.getRoot().setPadding(safe.left, 0, safe.right, 0);
            return insets;
        });
        setContentView(root);
        var bars = WindowCompat.getInsetsController(getWindow(), root);
        bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsetsCompat.Type.systemBars());
        note = state == null ? R.string.waterfall_camera : 0;
        if (state != null && state.getBoolean("settled")) {
            stage.restoreEnding();
            String page = state.getString("lesson");
            if (page != null && stage.lessonAvailable()) showLesson(ShadowLesson.valueOf(page));
        }
        updateControls();
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private TextView footerText() {
        TextView text = new TextView(this);
        text.setTextColor(0xffffdc95);
        text.setTextSize(16);
        text.setGravity(Gravity.CENTER);
        text.setPadding(dp(18), 0, dp(18), 0);
        text.setShadowLayer(dp(4), 0, 1, Color.BLACK);
        text.setCompoundDrawablePadding(dp(8));
        return text;
    }

    private FrameLayout.LayoutParams at(int w, int h, int gravity, int x, int y) {
        var p = new FrameLayout.LayoutParams(w < 0 ? w : dp(w), dp(h), gravity);
        p.setMargins(dp(x), dp(y), dp(x), dp(y));
        return p;
    }

    private void updateSoundIcon(ImageButton sound) {
        sound.setImageResource(audio.enabled() ? R.drawable.waterfall_sound_on : R.drawable.waterfall_sound_off);
        sound.setContentDescription(getString(audio.enabled() ? R.string.waterfall_mute : R.string.waterfall_unmute));
    }

    private GradientDrawable surface(boolean primary) {
        GradientDrawable surface = new GradientDrawable();
        surface.setCornerRadius(dp(24));
        surface.setColor(primary ? 0xee8c2e1b : 0x66201613);
        surface.setStroke(dp(1), 0x99fbd690);
        return surface;
    }

    private Button button(boolean primary) {
        Button b = new Button(this);
        b.setBackground(surface(primary));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(primary ? dp(18) : 0, 0, primary ? dp(18) : 0, 0);
        b.setTextColor(0xffffecc7);
        b.setTextSize(15);
        return b;
    }

    private void showLesson(ShadowLesson page) {
        lesson = page;
        stage.illustrate(page);
        if (page != null) {
            reading.lessonLabel.setText(page.label);
            reading.lessonTitle.setText(page.title);
            reading.lessonBody.setText(page.body);
            reading.lessonScroll.scrollTo(0, 0);
            reading.getRoot().setAlpha(0);
            reading.getRoot().animate().alpha(1).setDuration(240).start();
        }
        reading.getRoot().setVisibility(page == null ? View.GONE : View.VISIBLE);
        updateControls();
    }

    @SuppressWarnings("deprecation") // Request storage only on Android 7–9 and only for Save.
    private void saveMovie() {
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            storage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        } else {
            export.start(getApplicationContext(), take, audio.enabled(), true);
        }
    }

    private void deliverMovie() {
        if (!resumed || isFinishing() || isDestroyed()) return;
        if (export.consumeFailure()) {
            Toast.makeText(this, R.string.waterfall_movie_failed, Toast.LENGTH_LONG).show();
        }
        File movie = export.consumeShare();
        if (movie == null) return;
        try {
            startActivity(Intent.createChooser(StageMovies.share(this, movie),
                    getString(R.string.waterfall_movie_title)));
        } catch (android.content.ActivityNotFoundException | IllegalArgumentException | SecurityException e) {
            Toast.makeText(this, R.string.waterfall_share_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void updateMovieBar() {
        boolean busy = export.busy();
        boolean saved = export.saved(audio.enabled());
        save.setClickable(!busy && !saved);
        save.setFocusable(!busy && !saved);
        save.setCompoundDrawablesRelativeWithIntrinsicBounds(busy ? 0 :
                saved ? R.drawable.waterfall_check : R.drawable.waterfall_save, 0, 0, 0);
        if (export.publishing()) save.setText(R.string.waterfall_saving);
        else if (busy) save.setText(getString(R.string.waterfall_encoding, export.progress.getValue()));
        else save.setText(saved ? R.string.waterfall_saved : R.string.waterfall_save);
        share.setText(busy ? R.string.waterfall_cancel : R.string.waterfall_share);
        share.setCompoundDrawablesRelativeWithIntrinsicBounds(busy ? 0 : R.drawable.waterfall_share, 0, 0, 0);
        share.setVisibility(export.publishing() ? View.GONE : View.VISIBLE);
        movieDivider.setVisibility(share.getVisibility());
    }

    private void act() {
        note = 0;
        if (story.act == CurtainStory.Act.FINALE) {
            if (lesson != null) showLesson(null);
            story.reset();
            stage.reset();
            export.reset();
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

    private boolean stamped;

    private void updateControls() {
        boolean done = story.act == CurtainStory.Act.FINALE;
        if (done && !stamped) {
            stamped = true;
            com.yingjian.feiyi.ui.Passport.earn(this, com.yingjian.feiyi.ui.Passport.Stamp.STAGE);
        }
        if (!done) repeatWithCamera = false;
        if (done && camera != null) {
            repeatWithCamera = true;
            stopCamera();
            wantsCamera = false;
        }
        if (stage.touched()) note = 0;
        boolean playing = stage.isReplaying();
        boolean options = take.offerMovie();
        if (playing && audio.enabled()) export.prepareSound(getApplicationContext());
        else if (!options || !audio.enabled()) export.stopPreparing();
        boolean returnToEnd = playing || lesson != null || options;
        if (returnToCurtain.isEnabled() != returnToEnd) {
            returnToCurtain.setEnabled(returnToEnd);
        }
        back.setVisibility(export.publishing() ? View.INVISIBLE : View.VISIBLE);
        back.setContentDescription(getString(export.busy() ? R.string.waterfall_cancel :
                returnToEnd ? R.string.waterfall_return : R.string.waterfall_leave));
        sound.setEnabled(!export.busy());
        movieBar.setVisibility(options ? View.VISIBLE : View.GONE);
        if (options) updateMovieBar();
        int visible = playing ? View.GONE : View.VISIBLE;
        title.setVisibility(visible);
        action.setVisibility(export.busy() ? View.GONE : visible);
        footer.setVisibility(options ? View.GONE : visible);
        int watch = stage.canReplay() ? View.VISIBLE : View.GONE;
        replay.setVisibility(watch);
        divider.setVisibility(watch);
        if (playing) return;
        boolean learn = done && stage.lessonAvailable();
        int next = done ? R.string.waterfall_finish : note != 0 ? note : stage.hint();
        if (learn) next = lesson == null ? R.string.waterfall_learn : lesson.action;
        if (next != previousHint) {
            hint.setText(next);
            hint.setClickable(learn);
            hint.setFocusable(learn);
            hint.setTextColor(learn ? 0xffffdc95 : 0xfffff2d1);
            hint.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0,
                    learn && lesson != ShadowLesson.LIGHT ? R.drawable.waterfall_next : 0, 0);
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
            }
        }
        updateControls();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        audio.setResumed(true);
        stage.setRunning(true);
        deliverMovie();
    }

    @Override protected void onPause() {
        resumed = false;
        stage.setRunning(false);
        audio.setResumed(false);
        super.onPause();
    }

    @Override protected void onDestroy() {
        audio.release();
        super.onDestroy();
    }

    @Override protected void onStop() {
        started = false;
        stopCamera();
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("act", story.act.ordinal());
        out.putInt("callingSide",story.callingSide);
        out.putBoolean("hands", wantsCamera);
        out.putBoolean("repeatWithCamera", repeatWithCamera);
        out.putBoolean("settled", stage.lessonAvailable());
        if (lesson != null) out.putString("lesson", lesson.name());
        super.onSaveInstanceState(out);
    }
}
