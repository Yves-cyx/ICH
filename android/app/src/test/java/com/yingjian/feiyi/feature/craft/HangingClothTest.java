package com.yingjian.feiyi.feature.craft;

import org.junit.Test;
import static org.junit.Assert.*;

public class HangingClothTest {
    @Test public void pinnedCornersStayOnLineAndHemResponds() {
        HangingCloth a = new HangingCloth();
        HangingCloth free = new HangingCloth();
        a.grip(.75f,1);
        a.pull(.22f,-.28f);
        for(int i=1;i<=30;i++) {
            a.advance(i/60f,1/60f);
            free.advance(i/60f,1/60f);
        }
        assertEquals(0,a.dx(1/12f,0),1e-6);
        assertEquals(0,a.dy(11/12f,0),1e-6);
        assertTrue(a.dx(.75f,1) - free.dx(.75f,1) > .12f);
        assertTrue(a.dy(.75f,1) - free.dy(.75f,1) < -.14f);
        a.release();
        for (int i=31;i<=210;i++) {
            a.advance(i/60f,1/60f);
            free.advance(i/60f,1/60f);
        }
        assertEquals(free.dx(.75f,1),a.dx(.75f,1),.001);
        assertEquals(free.dy(.75f,1),a.dy(.75f,1),.001);
    }

    @Test public void boundedAfterPauseAndExtremeDrag() {
        HangingCloth a = new HangingCloth();
        a.grip(.5f,.7f);
        a.pull(120,-130);
        for(int i=0;i<100;i++) a.advance(i,1);
        assertTrue(Math.abs(a.dx(.5f,.7f)) <= .28);
        assertTrue(Math.abs(a.dy(.5f,.7f)) <= .341);
        a.reset();
        assertEquals(0,a.dx(1,1),0);
        assertEquals(0,a.dy(0,1),0);
    }
}
