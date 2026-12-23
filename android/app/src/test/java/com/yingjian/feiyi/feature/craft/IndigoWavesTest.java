package com.yingjian.feiyi.feature.craft;

import org.junit.Test;
import static org.junit.Assert.*;

public class IndigoWavesTest {
    private static float energy(IndigoWaves waves) {
        float sum=0;
        for(float h:waves.heights()) sum+=h*h;
        return sum;
    }

    @Test public void wavesTravelAndDecay() {
        IndigoWaves waves=new IndigoWaves();
        waves.disturb(.5f,.5f,.04f,1);
        assertEquals(0,waves.height(.625f,.5f),0);
        for(int i=0;i<25;i++) waves.advance(1/60f);
        assertTrue(Math.abs(waves.height(.625f,.5f))>.01f);
        float start=energy(waves);
        for(int i=0;i<300;i++) waves.advance(1/60f);
        assertTrue(energy(waves)<start*.02f);
    }

    @Test public void wavesUseElapsedTime() {
        IndigoWaves a=new IndigoWaves(),b=new IndigoWaves();
        a.disturb(.35f,.65f,.025f,-.84f);
        b.disturb(.35f,.65f,.025f,-.84f);
        for(int i=0;i<90;i++) a.advance(1/90f);
        for(int i=0;i<30;i++) b.advance(1/30f);
        assertArrayEquals(a.heights(),b.heights(),.0001f);
    }

    @Test public void rapidRepeatedSplashesStayBounded() {
        IndigoWaves waves=new IndigoWaves();
        for(int i=0;i<320;i++) {
            waves.disturb(.5f,.48f,.025f,-1.3f);
            waves.disturb(-.1f,1.1f,.03f,.7f);
            waves.advance(i%2==0 ? .13f : .011f);
        }
        for(float h:waves.heights()) assertTrue(Float.isFinite(h) && Math.abs(h)<20);
        assertEquals(0,waves.height(0,0),0);
    }

    @Test public void wickingIsVisibleInPreviewAndSavedPattern() {
        DyeExposure dye=new DyeExposure();
        float initial=dye.penetration(.4f,.5f,.50f);
        dye.soak(.5f,3.5f);
        float after=dye.penetration(.4f,.5f,.50f);
        assertTrue(after>initial);
        assertEquals(0,dye.penetration(.4f,.1f,.50f),0);
        assertEquals(1,dye.penetration(.4f,0,1),0);
        DyeExposure restored=new DyeExposure();
        restored.restore(dye.snapshot());
        assertEquals(after,restored.penetration(.4f,.5f,.50f),0);
    }
}
