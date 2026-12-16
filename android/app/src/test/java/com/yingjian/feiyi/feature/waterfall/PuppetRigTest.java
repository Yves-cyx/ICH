package com.yingjian.feiyi.feature.waterfall;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;

public final class PuppetRigTest {
    private static final float EPS = .002f;
    private final PuppetRig.Arm arm = new PuppetRig.Arm(1);

    @Test public void bentAndUnreachablePosesKeepBothPiecesRigid() {
        for (int s : new int[]{-1,1}) {
            PuppetRig.Arm a = new PuppetRig.Arm(s);
            for (float x : new float[]{0,42,76,105,166,230,500}) {
                for (float y : new float[]{-410,-212,-128,-70,3,180}) {
                    for (float turn : new float[]{-22,0,22}) {
                        a.aim(s*x,y,turn);
                        assertEquals(78,Math.hypot(a.midX-a.x,a.midY-a.y),EPS);
                        assertEquals(76,Math.hypot(a.endX-a.midX,a.endY-a.midY),EPS);
                        assertTrue(a.endX*s>=a.x*s);
                        assertTrue(Float.isFinite(a.handAngle));
                    }
                }
            }
        }
    }

    @Test public void oneBootStaysPlantedWhileWalking() {
        PuppetRig.Leg l=new PuppetRig.Leg(-1),r=new PuppetRig.Leg(1);
        for (int i=-10;i<=10;i++) {
            l.step(i*.1f);
            r.step(i*.1f);
            assertEquals(PuppetRig.SOLE-18,Math.max(l.endY,r.endY),EPS);
            for (PuppetRig.Leg leg : new PuppetRig.Leg[]{l,r}) {
                assertEquals(73,Math.hypot(leg.midX-leg.x,leg.midY-leg.y),EPS);
                assertEquals(65,Math.hypot(leg.endX-leg.midX,leg.endY-leg.midY),EPS);
            }
        }
    }

    @Test public void fingertipLandsOnTheGoldLight() {
        PuppetRig.Controls controls = new PuppetRig.Controls();
        controls.update(Act.EXPLORE,new Finger(.6f,.49f,true),null,0,1);
        arm.aim(controls.right.x,controls.right.y,controls.right.turn);
        assertTrue(controls.right.point);
        double dx=arm.endX+PuppetRig.HAND*Math.cos(arm.handAngle);
        double dy=arm.endY+PuppetRig.HAND*Math.sin(arm.handAngle);
        assertEquals(1116,controls.bodyX+PuppetRig.SCALE*dx,.5);
        assertEquals(415,680+PuppetRig.SCALE*(dy-142),.5);
    }

    @Test public void bothHandsOpenAndFollowScreenSidesEvenIfDetectorReorders() {
        PuppetRig.Controls controls = new PuppetRig.Controls();
        Finger low=new Finger(.23f,.69f,true,-.7f);
        Finger high=new Finger(.77f,.31f,true,.6f);
        controls.update(Act.PART,high,low,0,1);
        assertTrue(controls.left.x<0 && controls.right.x>0);
        assertTrue(controls.left.y>controls.right.y);
        assertFalse(controls.left.point || controls.right.point);
        float l=controls.left.x, r=controls.right.turn;
        controls.update(Act.PART,low,high,0,1);
        assertEquals(l,controls.left.x,EPS);
        assertEquals(r,controls.right.turn,EPS);
        controls.update(Act.PART,low,new Finger(.77f,.31f,true,-.6f),0,1);
        assertNotEquals(r,controls.right.turn,1);
    }

    @Test public void signalLossRelaxesArmsAndResetRestoresFirstPose() {
        PuppetRig.Controls controls = new PuppetRig.Controls();
        float initial=controls.bodyX;
        controls.update(Act.BECKON,new Finger(.68f,.14f,true),null,0,1);
        float raised=controls.right.y;
        controls.update(Act.BECKON,null,null,0,1);
        assertTrue(controls.right.y>raised);
        assertNotEquals(initial,controls.bodyX,1);
        controls.reset();
        assertEquals(initial,controls.bodyX,EPS);
    }
}
