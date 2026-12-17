package com.yingjian.feiyi.feature.waterfall;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;

public final class PuppetRigTest {
    private static final float EPS = .002f;
    private final PuppetRig.Arm arm = new PuppetRig.Arm(1);

    private final CurtainStory story=new CurtainStory();
    private void pose(PuppetRig.Controls controls, Act act, Finger a, Finger b, float t, float ease) {
        if (story.act!=act) story.restore(act,Math.round(t*1000));
        story.accept(a,b,Math.round(t*1000));
        controls.update(story,t,ease);
    }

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
        pose(controls,Act.EXPLORE,new Finger(.6f,.49f,true),null,0,1);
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
        pose(controls,Act.PART,high,low,0,1);
        assertTrue(controls.left.x<0 && controls.right.x>0);
        assertTrue(controls.left.y>controls.right.y);
        assertFalse(controls.left.point || controls.right.point);
        float l=controls.left.x, r=controls.right.turn;
        pose(controls,Act.PART,low,high,0,1);
        assertEquals(l,controls.left.x,EPS);
        assertEquals(r,controls.right.turn,EPS);
        pose(controls,Act.PART,low,new Finger(.77f,.31f,true,-.6f),0,1);
        assertNotEquals(r,controls.right.turn,1);
    }

    @Test public void signalLossRelaxesArmsAndResetRestoresFirstPose() {
        PuppetRig.Controls controls = new PuppetRig.Controls();
        float initial=controls.bodyX;
        pose(controls,Act.BECKON,new Finger(.68f,.14f,true),null,0,1);
        float raised=controls.right.y;
        pose(controls,Act.BECKON,null,null,.8f,1);
        assertTrue(controls.right.y>raised);
        assertNotEquals(initial,controls.bodyX,1);
        controls.reset();
        assertEquals(initial,controls.bodyX,EPS);
    }

    @Test public void missingLowHandDoesNotRaiseItselfLikeThePhoneRecording() {
        var controls=new PuppetRig.Controls();
        var left=new Finger(.12f,.62f,true);
        pose(controls,Act.BECKON,left,new Finger(.96f,.73f,true),8.36f,1);
        float before=controls.right.y;
        pose(controls,Act.BECKON,left,null,8.48f,.7f);
        assertEquals(before,controls.right.y,EPS);
        pose(controls,Act.BECKON,new Finger(.1f,.29f,true),null,9.5f,.8f);
        assertTrue(controls.left.y < -170);
        assertTrue(controls.right.y >= before);
    }

    @Test public void changingActsCannotSlideTheBodyHalfAStepInOneFrame() {
        var controls=new PuppetRig.Controls();
        pose(controls,Act.PART,null,null,3.52f,1);
        float start=controls.bodyX;
        pose(controls,Act.BECKON,null,null,3.56f,.4f);
        assertTrue(Math.abs(controls.bodyX-start)<10);
    }

    @Test public void bothBootsTakeTurnsHoldingTheirWorldPositionAcrossTheShift() {
        var controls=new PuppetRig.Controls();
        pose(controls,Act.PART,null,null,1,1);
        boolean liftLeft=false,liftRight=false;
        for(int i=0;i<=80;i++){
            float oldL=controls.feet.leftX, oldR=controls.feet.rightX;
            pose(controls,Act.BECKON,null,null,1.1f+i*.016f,.2f);
            var feet=controls.feet;
            boolean plantedL=Math.abs(feet.leftX-oldL)<EPS && feet.leftLift<EPS;
            boolean plantedR=Math.abs(feet.rightX-oldR)<EPS && feet.rightLift<EPS;
            assertTrue("slip at "+i, plantedL || plantedR);
            liftLeft |= feet.leftLift>10;
            liftRight |= feet.rightLift>10;
            for (int side:new int[]{-1,1}) {
                var leg=new PuppetRig.Leg(side);
                controls.plant(leg);
                assertEquals(side<0 ? feet.leftX : feet.rightX, controls.bodyX+leg.endX*PuppetRig.SCALE,.1);
            }
        }
        assertTrue(liftLeft && liftRight);
        assertEquals(1110,controls.bodyX,.1);
    }

    @Test public void pullingLowersHipsAndOneRaisedHandTiltsTheTorso() {
        var controls=new PuppetRig.Controls();
        var l=new Finger(.35f,.5f,true);
        var r=new Finger(.65f,.5f,true);
        pose(controls,Act.PART,l,r,1,1);
        pose(controls,Act.PART,l,r,1.2f,1);
        pose(controls,Act.PART,new Finger(.27f,.5f,true),new Finger(.73f,.5f,true),1.3f,1);
        assertTrue(controls.drop>5);
        pose(controls,Act.BECKON,l,r,2,1);
        pose(controls,Act.BECKON,l,r,2.2f,1);
        pose(controls,Act.BECKON,l,new Finger(.65f,.25f,true),2.4f,1);
        assertTrue(controls.lean< -2);
        assertTrue(controls.right.wave>0);
        assertEquals(0,controls.left.wave,0);
    }

    @Test public void handsHeldHighDuringThePromptToLowerDoNotWave() {
        var controls=new PuppetRig.Controls();
        pose(controls,Act.BECKON,new Finger(.68f,.21f,true),null,2,1);
        assertEquals(0,controls.right.wave,0);
    }

    @Test public void elbowSlowsDownAtFullReachInsteadOfSnappingStraight() {
        // A straight wrist target near the combined 154-unit sleeve and forearm length.
        arm.aim(42+54+152,-128,0);
        float y=arm.midY;
        arm.aim(42+54+154,-128,0);
        assertTrue(Math.abs(arm.midY-y)<4);
        assertTrue(arm.endX>42+147);
    }

    @Test public void feetReachTheFloorDuringTravelAcrossAllThreeScenes() {
        var controls=new PuppetRig.Controls();
        pose(controls,Act.EXPLORE,null,null,0,1);
        for(int i=1;i<=375;i++){
            Act act=i<=100 ? Act.PART : i<=165 ? Act.BECKON : Act.FINALE;
            pose(controls,act,null,null,i*.016f,.19f);
            for (int side:new int[]{-1,1}){
                var leg=new PuppetRig.Leg(side);
                controls.plant(leg);
                var feet=controls.feet;
                float actualY=controls.hipY()+(leg.endY+18)*feet.scale;
                float y=side<0 ? feet.leftFloor-feet.leftLift : feet.rightFloor-feet.rightLift;
                assertEquals(y,actualY,.15);
                assertTrue(Float.isFinite(controls.lean));
            }
        }
        assertEquals(1271,controls.bodyX,.1f);
        assertEquals(.71,controls.feet.scale,.01);
    }
}
