package com.yingjian.feiyi.feature.waterfall;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Test;
import static com.yingjian.feiyi.feature.waterfall.StageScore.Cue;
import static org.junit.Assert.*;

public final class StageMixTest {
    private final short[][] cues=new short[Cue.values().length][0];

    @Test public void cachedSamplesGiveEveryRetryAFreshClockAndIdenticalAudio() {
        cues[Cue.SEAL.ordinal()]=new short[]{5000,6000,7000};
        short[] falls={300,-100}, theme={1200,200,400};
        StageMix.Bank bank=new StageMix.Bank(falls,theme,cues);
        StageMix cancelled=new StageMix(1_000_000,bank);
        cancelled.hit(Cue.SEAL);
        cancelled.mix(.5f,.8f);
        cancelled.render(ByteBuffer.allocate(2),1);

        StageMix retry=new StageMix(1_000_000,bank);
        StageMix reference=new StageMix(1_000_000,falls,theme,cues);
        ByteBuffer expected=ByteBuffer.allocate(48000);
        ByteBuffer[] pair={ByteBuffer.allocate(2000),ByteBuffer.allocate(2000)};
        ByteBuffer actual=ByteBuffer.allocate(48000);
        for (int i=0;i<24;i++) {
            if (i==12) {
                retry.hit(Cue.SEAL);
                reference.hit(Cue.SEAL);
            }
            ByteBuffer frame=pair[i&1];
            frame.clear();
            retry.render(frame,1000);
            actual.put(frame.array());
            reference.render(expected,1000);
        }
        assertArrayEquals(expected.array(),actual.array());
    }

    @Test public void loopsBedsIndependentlyAndAppendsLittleEndianSamples() {
        StageMix mix=new StageMix(1_000_000,new short[]{1000,-1000},new short[]{2000,0,0},cues);
        ByteBuffer pcm=ByteBuffer.allocate(10);
        pcm.putShort((short)0x1234);
        mix.render(pcm,1);
        mix.render(pcm,3);
        assertEquals(10,pcm.position());
        assertEquals(0x12,pcm.get(0));
        assertEquals(0x34,pcm.get(1));
        assertEquals(0,pcm.get(2));
        assertEquals(5,pcm.get(3)); // 1280 = 260 + 1020
        assertEquals(-260,pcm.getShort(4));
        assertEquals(260,pcm.getShort(6));
        assertEquals(760,pcm.getShort(8));
    }

    @Test public void cueStartsAtTheCurrentSampleAndReplacesItsPreviousVoice() {
        cues[Cue.PROBE.ordinal()]=new short[]{8000,4000};
        StageMix mix=new StageMix(1_000_000,new short[]{0},new short[]{0},cues);
        ByteBuffer pcm=ByteBuffer.allocate(10);
        mix.render(pcm,1);
        mix.hit(Cue.PROBE);
        mix.render(pcm,1);
        mix.hit(Cue.PROBE);
        mix.render(pcm,3);
        assertEquals(0,pcm.getShort(0));
        assertEquals(4000,pcm.getShort(2));
        assertEquals(4000,pcm.getShort(4));
        assertEquals(2000,pcm.getShort(6));
        assertEquals(0,pcm.getShort(8));
    }

    @Test public void overlappingHitsKeepHeadroomWithoutChangingSign() {
        for (int i=0;i<cues.length;i++) cues[i]=new short[]{32767,-32768};
        StageMix mix=new StageMix(1_000_000,new short[]{0},new short[]{0},cues);
        for (Cue cue:Cue.values()) mix.hit(cue);
        ByteBuffer pcm=ByteBuffer.allocate(4);
        mix.render(pcm,2);
        assertTrue(pcm.getShort(0)>27_000 && pcm.getShort(0)<=32_000);
        assertTrue(pcm.getShort(2)<-27_000 && pcm.getShort(2)>=-32_000);
    }

    @Test public void fadeAndGainChangesAreIndependentOfEncoderBufferBoundaries() {
        StageMix mix=new StageMix(1_000_000,new short[]{1000},new short[]{0},cues);
        ByteBuffer a=ByteBuffer.allocate((StageMix.RATE+1)*2);
        ByteBuffer b=ByteBuffer.allocate(a.capacity());
        mix.mix(1,0);
        mix.render(a,StageMix.RATE+1);
        mix.restart();
        mix.mix(1,0);
        while (b.hasRemaining()) mix.render(b,Math.min(521,b.remaining()/2));
        assertArrayEquals(a.array(),b.array());
        assertEquals(1000,a.getShort(2*8_000));
        assertEquals(500,a.getShort(2*(StageMix.RATE-1-6_600)));
        assertEquals(0,a.getShort(2*(StageMix.RATE-1)));
        assertEquals(0,a.getShort(2*StageMix.RATE));
    }

    @Test public void stereoDownmixHonorsBufferBoundsAndAvoidsOverflow() throws IOException {
        ByteBuffer source=ByteBuffer.allocate(14).order(ByteOrder.LITTLE_ENDIAN);
        source.putShort((short)1).putShort((short)32000).putShort((short)30000)
                .putShort((short)-32000).putShort((short)-30000).putShort((short)42);
        source.position(2);
        source.limit(10);
        short[] samples=new short[3];
        assertEquals(2,StageSamples.appendMono(source,2,samples,0));
        source.limit(12);
        assertEquals(3,StageSamples.appendMono(source,1,samples,2));
        assertArrayEquals(new short[]{31000,-31000,42},samples);
        assertThrows(IOException.class,()->StageSamples.appendMono(ByteBuffer.allocate(2),2,samples,0));
    }
}
