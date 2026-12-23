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
    static final int KNOT=6, LIFT=7, SWAY=8, ROLL=9, BLOOM=10, SWIRL=11, CLOTH=12;
    private static final int[] SAMPLES = {
            R.raw.craft10_shears, R.raw.craft10_crease, R.raw.craft10_block,
            R.raw.craft10_dip, R.raw.craft10_brush, R.raw.craft10_seal,
            R.raw.craft10_knot, R.raw.craft10_lift, R.raw.craft10_sway,
            R.raw.craft10_unroll, R.raw.craft10_bloom, R.raw.craft10_swirl,
            R.raw.craft10_rumple, R.raw.craft_wind };
    private static final float[] GAIN = {.50f,.41f,.59f,.56f,.29f,.67f,.35f,.50f,.24f,.43f,.22f,.27f,.33f};
    private static final int[] GAP = {116,155,78,370,142,210,115,440,280,500,900,209,230};
    private static final int WIND = SAMPLES.length - 1;
    private final SoundPool pool = new SoundPool.Builder().setMaxStreams(7)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
    private final int[] sounds = new int[SAMPLES.length];
    private final long[] last = new long[SAMPLES.length];
    private boolean active, enabled, loaded;
    private int ambience;
    private float bedGain, desiredGain;
    private long duckUntil;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable mix = new Runnable() {
        public void run() {
            if (!active || !enabled || ambience == 0) return;
            boolean duck = SystemClock.uptimeMillis() < duckUntil;
            float level = duck ? desiredGain*.37f : desiredGain;
            bedGain += (level-bedGain)*(duck ? .58f : .17f);
            pool.setVolume(ambience,bedGain,bedGain);
            if (duck || Math.abs(level-bedGain)>.001f) handler.postDelayed(this,32);
        }
    };

    static void bind(AppCompatActivity activity, Toolbar bar, View target) {
        target.setTag(R.id.craft_feedback, new CraftFeedback(activity, bar, target));
    }

    private CraftFeedback(AppCompatActivity activity, Toolbar bar, View target) {
        int loop = target instanceof CourtyardView ? R.raw.craft9_chime
                : target instanceof TieDyeView ? R.raw.craft9_vat
                : target instanceof WoodTypeView ? R.raw.craft9_eaves : SAMPLES[WIND];
        desiredGain = target instanceof CourtyardView ? .135f : .103f;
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
        for (int i = 0; i < sounds.length; i++) sounds[i] = pool.load(activity, i == WIND ? loop : SAMPLES[i], 1);
        activity.getLifecycle().addObserver((LifecycleEventObserver) (owner,event) -> {
            if (event == Lifecycle.Event.ON_DESTROY) {
                active = false;
                handler.removeCallbacks(mix);
                pool.setOnLoadCompleteListener(null);
                pool.release();
            } else if (event == Lifecycle.Event.ON_RESUME || event == Lifecycle.Event.ON_PAUSE) {
                active = event == Lifecycle.Event.ON_RESUME;
                if (active) {
                    enabled = settings.getBoolean("audio", true);
                    toggle.setChecked(enabled);
                }
                updateAudio();
            }
        });
    }

    private void updateAudio() {
        handler.removeCallbacks(mix);
        if (active && enabled && loaded) {
            if (ambience == 0) {
                bedGain = 0;
                ambience = pool.play(sounds[WIND],0,0,1,-1,1f);
            }
            mix.run();
        } else if (!active || !enabled) {
            pool.autoPause();
            pool.stop(ambience);
            ambience = 0;
        }
    }

    static void play(View target, int sound) {
        playAt(target,sound,.5f,1f);
    }

    static void playAt(View target, int sound, float position, float force) {
        CraftFeedback f = (CraftFeedback) target.getTag(R.id.craft_feedback);
        if (f == null || !f.active) return;
        long now = SystemClock.uptimeMillis();
        if (now - f.last[sound] < GAP[sound]) return;
        f.last[sound] = now;
        if (sound==SEAL || sound==SNIP || sound==KNOT || sound==WOOD || sound==PAPER || sound==WATER) {
            target.performHapticFeedback(sound == SEAL ?
                    HapticFeedbackConstants.LONG_PRESS : HapticFeedbackConstants.CLOCK_TICK);
        }
        if (!f.enabled) return;
        float pan = Math.min(.33f,Math.max(-.33f,(position-.5f)*.66f));
        float weight = Math.max(.3f,Math.min(1.3f,force));
        float volume = GAIN[sound]*weight;
        float pitch = sound==BLOOM ? 1 : .97f + (now%71)*.001f + (weight-1)*.17f;
        f.pool.play(f.sounds[sound],volume*(1-Math.max(0,pan)),volume*(1+Math.min(0,pan)),
                sound==BLOOM ? 4 : 2,0,pitch);
        f.duckUntil = Math.max(f.duckUntil, now + (sound==BLOOM ? 1100L : 215L));
        f.handler.removeCallbacks(f.mix);
        f.mix.run();
    }
}
