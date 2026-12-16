package com.yingjian.feiyi.feature.waterfall;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;

public final class CurtainStoryTest {
    private final CurtainStory story = new CurtainStory();
    private final Finger target = new Finger(.6f,.52f,true);
    private final Finger left = new Finger(.15f,.52f,true);
    private final Finger right = new Finger(.85f,.52f,true);
    private final Finger high = new Finger(.55f,.22f,true);
    private long tick;

    private void hold(Finger a,Finger b,int ms) {
        for(int time=0; time<=ms; time+=50) {
            story.accept(a,b,tick);
            tick+=50;
        }
    }

    @Test public void onlyExtendedFingerOnWaterCanAdvance() {
        hold(new Finger(.6f,.5f,false),null,500);
        hold(left,null,500);
        assertEquals(Act.EXPLORE,story.act);
        hold(left,target,450);
        assertEquals(Act.PART,story.act);
    }

    @Test public void interruptionNeverCountsAsHolding() {
        hold(target,null,150);
        hold(null,null,300);
        hold(target,null,180);
        tick+=800;
        hold(target,null,180);
        assertEquals(Act.EXPLORE,story.act);
    }

    @Test public void outstretchedHandsCannotSkipJoining() {
        hold(target,null,500);
        hold(left,right,800);
        assertFalse(story.joined);
        assertEquals(0f,story.opening,.001f);
        hold(target,right,200);
        assertTrue(story.joined);
        hold(left,target,100);
        assertTrue(story.opening>0 && story.opening<1);
        float before = story.opening;
        hold(left,null,500);
        assertEquals(before,story.opening,0f);
        assertEquals(Act.PART,story.act);
    }

    @Test public void fullSequenceCanBeReplayed() {
        hold(target,null,450);
        hold(target,right,200);
        hold(right,left,300);
        assertEquals(Act.BECKON,story.act);
        assertEquals(1f,story.opening,0);
        hold(high,null,500);
        assertEquals(Act.BECKON,story.act);
        hold(left,right,200);
        hold(left,high,350);
        assertEquals(Act.FINALE,story.act);
        story.reset();
        assertEquals(Act.EXPLORE,story.act);
        assertFalse(story.joined);
        assertFalse(story.lowered);
        assertEquals(0f,story.opening,0f);
    }
}
