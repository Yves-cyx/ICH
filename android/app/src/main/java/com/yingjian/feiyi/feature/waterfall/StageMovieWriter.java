package com.yingjian.feiyi.feature.waterfall;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.function.IntConsumer;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static android.media.MediaCodec.*;
import static android.media.MediaFormat.*;

/** One offline render. Both tracks use the same clock, regardless of how fast the device encodes. */
final class StageMovieWriter {
    private static final int FPS=24;
    private static final int SAMPLES=StageMix.RATE/FPS;
    private static final int HOLD_MS=1250;
    private static final StageScore.Output SILENT=new StageScore.Output() {
        public void restart() {}
        public void hit(StageScore.Cue cue) {}
        public void mix(float water,float music) {}
    };

    private final MediaMuxer muxer;
    private final ArrayList<Packet> waiting=new ArrayList<>();
    private final int tracks;
    private int formats;
    private record Packet(int track,ByteBuffer bytes,BufferInfo info) {}

    StageMovieWriter(Context context,StageRecording.Playback movie,StageMix.Bank bank,File target,
                     IntConsumer progress) throws IOException {
        long count=((movie.durationMs()+HOLD_MS)*FPS+999)/1000;
        boolean sound=bank!=null;
        StageMix mix=sound ? new StageMix(timestamp(count),bank) : null;
        checkCancelled();
        StageScene scene=new StageScene(context.getAssets());
        tracks=sound ? 2 : 1;
        muxer=new MediaMuxer(target.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        try (Track video=new Track(MIMETYPE_VIDEO_AVC);
             Track audio=sound ? new Track(MIMETYPE_AUDIO_AAC) : null) {
            var sizes=video.codec.getCodecInfo().getCapabilitiesForType(MIMETYPE_VIDEO_AVC)
                    .getVideoCapabilities();
            int width=0;
            for (int candidate:new int[]{1280,960,640}) {
                if (sizes.areSizeAndRateSupported(candidate,candidate*9/20,FPS)) {
                    width=candidate;
                    break;
                }
            }
            if (width==0) throw new IOException("No supported AVC stage resolution");
            int height=width*9/20;
            MediaFormat image=createVideoFormat(MIMETYPE_VIDEO_AVC,width,height);
            image.setInteger(KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            int rate=width==1280 ? 4_000_000 : width==960 ? 2_400_000 : 1_200_000;
            image.setInteger(KEY_BIT_RATE,sizes.getBitrateRange().clamp(rate));
            image.setInteger(KEY_FRAME_RATE,FPS);
            image.setInteger(KEY_I_FRAME_INTERVAL,1);
            video.codec.configure(image,null,null,CONFIGURE_FLAG_ENCODE);
            if (sound) {
                MediaFormat pcm=createAudioFormat(MIMETYPE_AUDIO_AAC,StageMix.RATE,1);
                pcm.setInteger(KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);
                pcm.setInteger(KEY_BIT_RATE,64000);
                audio.codec.configure(pcm,null,null,CONFIGURE_FLAG_ENCODE);
                audio.codec.start();
            }
            try (MovieSurface surface=new MovieSurface(video.codec.createInputSurface())) {
                surface.prepare(width,height);
                video.codec.start();
                scene.prepareMovie(width,height);
                try (Frames frames=new Frames(scene,movie,mix,width,height)) {
                    int percent=0;
                    Future<Boolean> pending=frames.draw(0);
                    for (long i=0;i<count;i++) {
                        checkCancelled();
                        boolean upload=frames.await(pending);
                        // The producer now writes the other slot while EGL and both
                        // encoders consume this one. Only one draw can be outstanding.
                        int slot=(int)(i&1);
                        if (i+1<count) pending=frames.draw(i+1);
                        video.drain(false);
                        if (upload) surface.upload(frames.images[slot]);
                        surface.submit(timestamp(i));
                        if (sound) audio.push(frames.pcm[slot].array(),i*SAMPLES,SAMPLES);
                        int next=(int)((i+1)*99/count);
                        if (percent!=next) progress.accept(percent=next);
                    }
                }
                video.codec.signalEndOfInputStream();
                if (sound) audio.push(null,count*SAMPLES,0);
                video.drain(true);
                if (sound) audio.drain(true);
                checkCancelled();
                if (formats!=tracks || video.samples==0 || (sound && audio.samples==0))
                    throw new IOException("Empty movie track");
                muxer.stop();
            }
        } finally {
            muxer.release();
        }
    }

    /** A pair of reusable buffers, independent of the length of the play. */
    private static final class Frames implements AutoCloseable {
        final Bitmap[] images=new Bitmap[2];
        final Canvas[] canvases=new Canvas[2];
        final ByteBuffer[] pcm=new ByteBuffer[2];
        final ExecutorService painter=Executors.newSingleThreadExecutor();
        final StageScene scene;
        final StageRecording.Playback movie;
        final StageMix mix;
        long previous;
        boolean held;

        Frames(StageScene scene,StageRecording.Playback movie,StageMix mix,int width,int height) {
            this.scene=scene;
            this.movie=movie;
            this.mix=mix;
            for (int i=0;i<2;i++) {
                images[i]=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
                canvases[i]=new Canvas(images[i]);
                if (mix!=null) pcm[i]=ByteBuffer.allocate(SAMPLES*2);
            }
        }

        Future<Boolean> draw(long index) {
            return painter.submit(()->{
                int slot=(int)(index&1);
                boolean changed=!held;
                if (changed) {
                    long ms=timestamp(index)/1000;
                    held=movie.advance(ms-previous,mix==null ? SILENT : mix);
                    previous=ms;
                    scene.replay(canvases[slot],images[slot].getWidth(),images[slot].getHeight(),movie);
                }
                // During the final hold, keep the texture and let the gong ring out.
                if (mix!=null) {
                    pcm[slot].clear();
                    mix.render(pcm[slot],SAMPLES);
                }
                return changed;
            });
        }

        boolean await(Future<Boolean> pending) throws IOException {
            try {
                return pending.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException();
            } catch (ExecutionException e) {
                throw new IOException("Could not draw movie frame",e.getCause());
            }
        }

        @Override public void close() {
            // On cancellation let any outstanding Canvas call finish before recycling.
            painter.execute(()->{
                for (Bitmap image:images) image.recycle();
            });
            painter.shutdown();
        }
    }

    private static long timestamp(long frame) { return frame*1_000_000/FPS; }

    private static void checkCancelled() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
    }

    private final class Track implements AutoCloseable {
        final MediaCodec codec;
        private final BufferInfo info=new BufferInfo();
        private int index=-1,samples;
        private boolean ended;

        Track(String mime) throws IOException { codec=MediaCodec.createEncoderByType(mime); }

        void push(byte[] samples,long start,int length) throws IOException {
            long deadline=SystemClock.elapsedRealtime()+10000;
            do {
                checkCancelled();
                drain(false);
                int slot=codec.dequeueInputBuffer(5000);
                if (slot<0) {
                    if (SystemClock.elapsedRealtime()>deadline) throw new IOException("AAC input stalled");
                    continue;
                }
                ByteBuffer buffer=codec.getInputBuffer(slot);
                buffer.clear();
                int amount=Math.min(length,buffer.remaining()/2);
                if (amount==0 && length>0) throw new IOException("Empty AAC input buffer");
                if (amount>0) buffer.put(samples,(SAMPLES-length)*2,amount*2);
                codec.queueInputBuffer(slot,0,2*amount,start*1_000_000/StageMix.RATE,
                        length==0 ? BUFFER_FLAG_END_OF_STREAM : 0);
                start+=amount;
                length-=amount;
                if (length==0) return;
            } while (true);
        }

        void drain(boolean flush) throws IOException {
            long deadline=SystemClock.elapsedRealtime()+10000;
            while (!ended) {
                checkCancelled();
                int slot=codec.dequeueOutputBuffer(info,flush ? 10000 : 0);
                if (slot==INFO_TRY_AGAIN_LATER) {
                    if (!flush) return;
                    if (SystemClock.elapsedRealtime()>deadline) throw new IOException("Encoder stalled");
                } else if (slot==INFO_OUTPUT_FORMAT_CHANGED) {
                    index=muxer.addTrack(codec.getOutputFormat());
                    if (++formats==tracks) {
                        muxer.start();
                        for (Packet p:waiting) muxer.writeSampleData(p.track,p.bytes,p.info);
                        waiting.clear();
                    }
                } else if (slot>=0) {
                    try {
                        if (info.size>0 && info.presentationTimeUs>=0 &&
                                (info.flags&BUFFER_FLAG_CODEC_CONFIG)==0) {
                            write(codec.getOutputBuffer(slot));
                            samples++;
                        }
                        ended=(info.flags&BUFFER_FLAG_END_OF_STREAM)!=0;
                    } finally {
                        codec.releaseOutputBuffer(slot,false);
                    }
                }
            }
        }

        private void write(ByteBuffer bytes) throws IOException {
            if (formats==tracks) {
                muxer.writeSampleData(index,bytes,info);
                return;
            }
            // One encoder may deliver samples before the other reports its format.
            if (waiting.size()>=100) throw new IOException("Missing encoder format");
            ByteBuffer copy=ByteBuffer.allocateDirect(info.size);
            copy.put(bytes).flip();
            BufferInfo saved=new BufferInfo();
            saved.set(0,info.size,info.presentationTimeUs,info.flags);
            waiting.add(new Packet(index,copy,saved));
        }

        @Override public void close() { codec.release(); }
    }
}
