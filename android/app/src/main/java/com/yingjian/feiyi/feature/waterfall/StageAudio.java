package com.yingjian.feiyi.feature.waterfall;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.SoundPool;
import android.os.Build;
import android.util.Log;
import android.util.SparseBooleanArray;
import com.yingjian.feiyi.R;

import static com.yingjian.feiyi.feature.waterfall.StageScore.Cue;

/** All callbacks run on the activity thread. Late loads may start beds, never past gestures. */
final class StageAudio implements StageScore.Output {
    private static final String TAG="WaterfallAudio";
    private final AudioManager manager;
    private final AudioManager.OnAudioFocusChangeListener focusListener=this::focusChanged;
    private AudioFocusRequest request;
    private SoundPool pool;
    private final SparseBooleanArray ready=new SparseBooleanArray();
    private final int[] samples=new int[Cue.values().length];
    private final int[] voices=new int[samples.length];
    private int falls,theme,waterStream,musicStream;
    private float water=.26f,music=.51f;
    private boolean enabled,resumed,requested,focused;

    StageAudio(Context context,boolean enabled) {
        this.enabled=enabled;
        manager=context.getSystemService(AudioManager.class);
        var attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        if (Build.VERSION.SDK_INT>=26) {
            request=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs).setOnAudioFocusChangeListener(focusListener).build();
        }
        try {
            pool=new SoundPool.Builder().setMaxStreams(10).setAudioAttributes(attrs).build();
            pool.setOnLoadCompleteListener((source,id,status)->{
                if (source!=pool) return;
                if (status!=0) {
                    Log.w(TAG,"Cannot decode sample "+id);
                    return;
                }
                ready.put(id,true);
                if (id==falls || id==theme) startBeds();
            });
            // A quick first tap can finish before a slow decoder unpacks the two long loops.
            load(context,Cue.PROBE);
            load(context,Cue.JOINT);
            falls=pool.load(context,R.raw.waterfall_falls,1);
            theme=pool.load(context,R.raw.waterfall_theme,1);
            for (Cue cue:Cue.values()) {
                if (samples[cue.ordinal()]==0) load(context,cue);
            }
        } catch (RuntimeException e) {
            Log.w(TAG,"Continuing without stage audio",e);
            release();
        }
    }

    private void load(Context context,Cue cue) {
        samples[cue.ordinal()]=pool.load(context,resource(cue),1);
    }

    static int resource(Cue cue) {
        return switch (cue) {
            case JOINT -> R.raw.waterfall_joint;
            case PROBE -> R.raw.waterfall_probe;
            case GRIP -> R.raw.waterfall_grip;
            case OPEN -> R.raw.waterfall_open;
            case CALL -> R.raw.waterfall_call;
            case CHATTER -> R.raw.waterfall_chatter;
            case LEAP -> R.raw.waterfall_leap;
            case CHEER -> R.raw.waterfall_cheer;
            case BOW -> R.raw.waterfall_bow;
            case SEAL -> R.raw.waterfall_seal;
        };
    }

    boolean enabled() { return enabled; }

    void setEnabled(boolean value) {
        enabled=value;
        updatePlayback();
    }

    void setResumed(boolean value) {
        resumed=value;
        updatePlayback();
    }

    @SuppressWarnings("deprecation") // Android 7 uses the stream-based focus API.
    private void updatePlayback() {
        if (pool==null || manager==null) return;
        if (enabled && resumed) {
            if (requested) return;
            int result=Build.VERSION.SDK_INT>=26 ? manager.requestAudioFocus(request)
                    : manager.requestAudioFocus(focusListener,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN);
            requested=focused=result==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            startBeds();
        } else {
            focused=false;
            stopAll();
            if (!requested) return;
            requested=false;
            if (Build.VERSION.SDK_INT>=26) manager.abandonAudioFocusRequest(request);
            else manager.abandonAudioFocus(focusListener);
        }
    }

    private void focusChanged(int change) {
        if (!requested) return;
        focused=change==AudioManager.AUDIOFOCUS_GAIN;
        if (change==AudioManager.AUDIOFOCUS_LOSS) requested=false;
        if (focused) startBeds();
        else stopAll();
    }

    private void startBeds() {
        if (!focused || pool==null) return;
        if (waterStream==0 && ready.get(falls)) waterStream=pool.play(falls,water,water,10,-1,1);
        if (musicStream==0 && ready.get(theme)) musicStream=pool.play(theme,music,music,10,-1,1);
    }

    @Override public void mix(float water,float music) {
        if (Math.abs(this.water-water)>.008f) {
            this.water=water;
            if (waterStream!=0) pool.setVolume(waterStream,water,water);
        }
        if (Math.abs(this.music-music)>.008f) {
            this.music=music;
            if (musicStream!=0) pool.setVolume(musicStream,music,music);
        }
    }

    @Override public void hit(Cue cue) {
        int i=cue.ordinal();
        if (!focused || !ready.get(samples[i])) return;
        float gain=gain(cue);
        if (voices[i]!=0) pool.stop(voices[i]);
        voices[i]=pool.play(samples[i],gain,gain,1,0,1);
    }

    static float gain(Cue cue) {
        return switch (cue) {
            case JOINT -> .24f;
            case CHATTER,CHEER -> .34f;
            case OPEN,BOW -> .58f;
            default -> .50f;
        };
    }

    private void stopAll() {
        if (waterStream!=0) pool.stop(waterStream);
        if (musicStream!=0) pool.stop(musicStream);
        waterStream=musicStream=0;
        for (int i=0;i<voices.length;i++) {
            if (voices[i]!=0) pool.stop(voices[i]);
            voices[i]=0;
        }
    }

    @Override public void restart() {
        stopAll();
        water=.26f;
        music=.51f;
        startBeds();
    }

    void release() {
        setResumed(false);
        if (pool!=null) {
            pool.release();
            pool=null;
        }
    }
}
