package com.yingjian.feiyi.feature.waterfall;

import android.content.Context;
import com.yingjian.feiyi.R;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import static com.yingjian.feiyi.feature.waterfall.StageScore.Cue;

/** The export clock is the number of samples written, independent of encoder speed. */
final class StageMix implements StageScore.Output {
    // All twelve clips in scripts/waterfall_audio.py share this sample rate.
    static final int RATE=24_000;
    private static final int FADE=RATE*55/100;
    private final short[] falls,theme;
    private final short[][] cues;
    private final float[] gains;
    private final int[] offsets;
    private final long length;
    private long written;
    private int waterIndex,musicIndex;
    private float water,music,waterTarget,musicTarget;

    /** Immutable source samples. Every export still owns its own offsets and gain envelopes. */
    record Bank(short[] falls,short[] theme,short[][] cues) {
        static Bank load(Context context) throws IOException {
            StageSamples source=new StageSamples(context);
            return new Bank(source.decode(R.raw.waterfall_falls),
                    source.decode(R.raw.waterfall_theme),source.effects());
        }
    }

    StageMix(long durationUs,Bank bank) {
        this(durationUs,bank.falls,bank.theme,bank.cues);
    }

    StageMix(long durationUs,short[] falls,short[] theme,short[][] cues) {
        this.falls=falls;
        this.theme=theme;
        this.cues=cues;
        length=durationUs*RATE/1_000_000;
        offsets=new int[cues.length];
        gains=new float[cues.length];
        for (Cue cue:Cue.values()) gains[cue.ordinal()]=StageAudio.gain(cue);
        restart();
    }

    @Override public void restart() {
        written=waterIndex=musicIndex=0;
        water=waterTarget=.26f;
        music=musicTarget=.51f;
        for (int i=0;i<cues.length;i++) offsets[i]=cues[i].length;
    }

    @Override public void mix(float water,float music) {
        waterTarget=water;
        musicTarget=music;
    }

    @Override public void hit(Cue cue) {
        // SoundPool also replaces the previous voice when the same cue fires again.
        offsets[cue.ordinal()]=0;
    }

    void render(ByteBuffer pcm,int sampleCount) {
        pcm.order(ByteOrder.LITTLE_ENDIAN);
        for (int s=0;s<sampleCount;s++) {
            // Smooth level changes over a few milliseconds without block-size dependence.
            water+=(waterTarget-water)/96f;
            music+=(musicTarget-music)/96f;
            float value=falls[waterIndex++]*water+theme[musicIndex++]*music;
            if (waterIndex==falls.length) waterIndex=0;
            if (musicIndex==theme.length) musicIndex=0;
            for (int i=0;i<cues.length;i++) {
                if (offsets[i]<cues[i].length) value+=cues[i][offsets[i]++]*gains[i];
            }
            // Leave quiet passages untouched, softly limit overlapping drums and gongs.
            float excess=Math.abs(value)-27_000;
            if (excess>0) value=Math.copySign(27_000+5_000*excess/(5_000+excess),value);
            long left=length-1-written++;
            if (left<FADE) value*=Math.max(0L,left)/(float)FADE;
            pcm.putShort((short)Math.round(value));
        }
    }
}
