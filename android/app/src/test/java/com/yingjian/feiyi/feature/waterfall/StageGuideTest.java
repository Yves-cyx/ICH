package com.yingjian.feiyi.feature.waterfall;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;
import static com.yingjian.feiyi.feature.waterfall.StageGuide.Tip.*;

public final class StageGuideTest {
    private final CurtainStory story=new CurtainStory();
    private final StageGuide guide=new StageGuide();

    private static Finger at(float x,float y) { return new Finger(x,y,true); }

    private StageGuide.Tip waitFor(Finger a,Finger b,boolean camera,long start) {
        StageGuide.Tip tip=NONE;
        for(int i=0;i<=2600;i+=100) {
            story.accept(a,b,start+i);
            tip=guide.sample(story,camera,start+i);
        }
        return tip;
    }

    @Test public void bendsAndDirectionsWaitForARealStall() {
        Finger bent=new Finger(.6f,.49f,false);
        story.accept(bent,null,0);
        assertEquals(NONE,guide.sample(story,true,0));
        assertEquals(NONE,guide.sample(story,true,2000));
        assertEquals(STRAIGHTEN,guide.sample(story,true,2500));
        story.accept(at(.32f,.52f),null,2550);
        assertEquals(NONE,guide.sample(story,true,2550));
        assertEquals(RIGHT,waitFor(at(.32f,.52f),null,true,2600));
        story.accept(at(.6f,.5f),null,5300);
        assertEquals(NONE,guide.sample(story,true,5300));
        assertEquals(Act.EXPLORE,story.act);
    }

    @Test public void anImprovingGestureNeedsNoCoaching() {
        for(int i=0;i<=4400;i+=100){
            story.accept(at(.09f+i*.00008f,.5f),null,i);
            assertEquals(NONE,guide.sample(story,true,i));
        }
        assertEquals(RIGHT,waitFor(at(.44f,.5f),null,true,4500));
        assertEquals(UP,waitFor(at(.55f,.8f),null,true,7200));
        assertEquals(LEFT,waitFor(at(.89f,.5f),null,true,9900));
        assertEquals(DOWN,waitFor(at(.61f,.19f),null,true,12600));
    }

    @Test public void partDiagnosesOneHandHeightsAndGapInOrder() {
        story.restore(Act.PART,0);
        assertEquals(SECOND,waitFor(at(.4f,.45f),null,true,0));
        assertEquals(LEVEL,waitFor(at(.41f,.2f),at(.59f,.83f),true,2700));
        assertEquals(CLOSER,waitFor(at(.2f,.45f),at(.8f,.45f),true,5400));
        assertFalse(story.joined);
        for(int i=8100;i<8400;i+=50) {
            story.accept(at(.4f,.5f),at(.6f,.5f),i);
            assertEquals(NONE,guide.sample(story,true,i));
        }
        assertTrue(story.joined);
        assertEquals(WIDER,waitFor(at(.3f,.5f),at(.7f,.5f),true,8400));
        story.accept(at(.2f,.45f),at(.8f,.45f),11100);
        assertEquals(NONE,guide.sample(story,true,11100));
    }

    @Test public void loweringAndCallingHaveIndependentAdvice() {
        story.restore(Act.BECKON,0);
        assertEquals(LOWER,waitFor(at(.3f,.22f),null,true,0));
        assertEquals(HIGHER,waitFor(at(.3f,.65f),null,true,2700));
        story.accept(at(.3f,.23f),null,5400);
        assertEquals(NONE,guide.sample(story,true,5400));
        assertEquals(NONE,waitFor(at(.3f,.23f),null,true,5500));
        assertEquals(Act.FINALE,story.act);
    }

    @Test public void modeChangesMissingHandsAndReplayClearHistory() {
        assertEquals(FRAME,waitFor(null,null,true,0));
        assertEquals(NONE,waitFor(null,null,false,2700));
        assertEquals(TOUCH_LIGHT,waitFor(at(.2f,.4f),null,false,5400));
        guide.reset();
        assertEquals(NONE,guide.sample(story,false,12000));
        story.restore(Act.PART,12100);
        assertEquals(SECOND,waitFor(at(.4f,.5f),null,false,12100));
        assertEquals(NONE,guide.sample(story,true,14900));
        story.interrupt();
        assertEquals(NONE,guide.sample(story,false,15000));
    }
}
