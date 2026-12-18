package com.yingjian.feiyi.feature.waterfall;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.content.res.Resources;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.SystemClock;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import static com.yingjian.feiyi.feature.waterfall.StageScore.Cue;

/** Decodes the packaged score without opening any recording device. */
final class StageSamples {
    private final Resources resources;
    // Each source clip is capped at 900 KiB of PCM by the score generator.
    private final short[] scratch=new short[StageMix.RATE*20];

    StageSamples(Context context) { resources=context.getResources(); }

    short[][] effects() throws IOException {
        Cue[] cues=Cue.values();
        short[][] sounds=new short[cues.length][];
        for (Cue cue:cues) sounds[cue.ordinal()]=decode(StageAudio.resource(cue));
        return sounds;
    }

    short[] decode(int resource) throws IOException {
        MediaExtractor source=new MediaExtractor();
        try (AssetFileDescriptor fd=resources.openRawResourceFd(resource)) {
            source.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            source.selectTrack(0);
            MediaFormat format=source.getTrackFormat(0);
            MediaCodec codec=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            try {
                codec.configure(format,null,null,0);
                codec.start();
                return read(source,codec,format);
            } finally {
                codec.release();
            }
        } finally {
            source.release();
        }
    }

    private short[] read(MediaExtractor source,MediaCodec codec,MediaFormat format) throws IOException {
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        int channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        int count=0;
        boolean eof=false;
        long lastProgress=SystemClock.elapsedRealtime();
        while (true) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            int input=eof ? -1 : codec.dequeueInputBuffer(0);
            if (input>=0) {
                int size=source.readSampleData(codec.getInputBuffer(input),0);
                eof=size<0;
                if (eof) {
                    codec.queueInputBuffer(input,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                } else {
                    codec.queueInputBuffer(input,0,size,source.getSampleTime(),0);
                    source.advance();
                }
            }
            int output=codec.dequeueOutputBuffer(info,input<0 ? 5_000 : 0);
            if (output==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                MediaFormat raw=codec.getOutputFormat();
                channels=raw.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                if (raw.getInteger(MediaFormat.KEY_SAMPLE_RATE)!=StageMix.RATE ||
                        (raw.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                         raw.getInteger(MediaFormat.KEY_PCM_ENCODING)!=AudioFormat.ENCODING_PCM_16BIT)) {
                    throw new IOException("Unexpected score sample format: "+raw);
                }
            } else if (output>=0) {
                try {
                    if (info.size>0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0) {
                        ByteBuffer pcm=codec.getOutputBuffer(output);
                        count=appendMono(pcm,channels,scratch,count);
                    }
                } finally {
                    codec.releaseOutputBuffer(output,false);
                }
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0) break;
            }
            if (input>=0 || output>=0) lastProgress=SystemClock.elapsedRealtime();
            else if (SystemClock.elapsedRealtime()-lastProgress>10_000) {
                throw new IOException("Score decoder stalled");
            }
        }
        if (count==0) throw new IOException("Empty score sample");
        return Arrays.copyOf(scratch,count);
    }

    // Only the waterfall bed is stereo. Widen before adding so loud channels cannot wrap.
    static int appendMono(ByteBuffer pcm,int channels,short[] out,int offset) throws IOException {
        if ((channels!=1 && channels!=2) || pcm.remaining()%(channels*2)!=0 ||
                pcm.remaining()/(channels*2)>out.length-offset) {
            throw new IOException("Unexpected score sample size or channels");
        }
        pcm.order(ByteOrder.LITTLE_ENDIAN);
        while (pcm.hasRemaining()) {
            int value=pcm.getShort();
            if (channels==2) value=(value+pcm.getShort())/2;
            out[offset++]=(short)value;
        }
        return offset;
    }
}
