package com.yingjian.feiyi.feature.craft;

import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MenuItem;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;

import com.yingjian.feiyi.R;

final class CraftFeedback {
    static final int SNIP = 0, PAPER = 1, WOOD = 2, WATER = 3, BRUSH = 4, SEAL = 5;
    private static final int[] SAMPLES = { R.raw.craft_snip, R.raw.craft_paper, R.raw.craft_block,
            R.raw.craft_water, R.raw.craft_brush, R.raw.craft_seal, R.raw.craft_wind };
    private static final int WIND = SAMPLES.length - 1;
    private final SoundPool pool = new SoundPool.Builder().setMaxStreams(5)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
    private final int[] sounds = new int[SAMPLES.length];
    private final long[] last = new long[SAMPLES.length];
    private boolean active, enabled, loaded;
    private int ambience;

    static void bind(AppCompatActivity activity, Toolbar bar, View target) {
        target.setTag(R.id.craft_feedback, new CraftFeedback(activity, bar));
    }

    private CraftFeedback(AppCompatActivity activity, Toolbar bar) {
        android.content.SharedPreferences settings = activity.getSharedPreferences("craft", 0);
        enabled = settings.getBoolean("audio", true);
        MenuItem toggle = bar.getMenu().add(R.string.craft_audio).setCheckable(true).setChecked(enabled);
        toggle.setOnMenuItemClickListener(item -> {
            enabled = !enabled;
            toggle.setChecked(enabled);
            settings.edit().putBoolean("audio", enabled).apply();
            updateAudio();
            return true;
        });
        pool.setOnLoadCompleteListener((p, sample, status) -> {
            if (sample == sounds[WIND] && status == 0) {
                loaded = true;
                updateAudio();
            }
        });
        for (int i = 0; i < sounds.length; i++) sounds[i] = pool.load(activity, SAMPLES[i], 1);
        activity.getLifecycle().addObserver((LifecycleEventObserver) (owner,event) -> {
            if (event == Lifecycle.Event.ON_DESTROY) {
                active = false;
                pool.setOnLoadCompleteListener(null);
                pool.release();
            } else if (event == Lifecycle.Event.ON_RESUME || event == Lifecycle.Event.ON_PAUSE) {
                active = event == Lifecycle.Event.ON_RESUME;
                updateAudio();
            }
        });
    }

    private void updateAudio() {
        if (active && enabled && loaded && ambience == 0)
            ambience = pool.play(sounds[WIND], .064f, .064f, 1, -1, 1f);
        else if (!active || !enabled) {
            pool.autoPause();
            pool.stop(ambience);
            ambience = 0;
        }
    }

    static void play(View target, int sound) {
        CraftFeedback f = (CraftFeedback) target.getTag(R.id.craft_feedback);
        if (f == null || !f.active) return;
        long now = SystemClock.uptimeMillis();
        if (now - f.last[sound] < (sound == BRUSH ? 230 : 95)) return;
        f.last[sound] = now;
        if (sound != BRUSH) target.performHapticFeedback(sound == SEAL ?
                HapticFeedbackConstants.LONG_PRESS : HapticFeedbackConstants.CLOCK_TICK);
        if (!f.enabled) return;
        float volume = sound == BRUSH ? .27f : .57f;
        f.pool.play(f.sounds[sound], volume, volume, 2, 0, .96f + (now % 91) * .001f);
    }
}
