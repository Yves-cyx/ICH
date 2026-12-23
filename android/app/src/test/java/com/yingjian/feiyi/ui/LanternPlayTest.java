package com.yingjian.feiyi.ui;

import com.yingjian.feiyi.data.Models.Work;
import org.junit.Test;
import static org.junit.Assert.*;

public class LanternPlayTest {
    private static final float EPS = .001f;

    @Test public void touchesAreBoundedAndDoNotRewriteTheStoredWork() {
        Work original = new Work();
        original.name = "我的戏";
        original.shape = "lady";
        original.x = .33f;
        LanternPlay play = new LanternPlay();
        play.take(original);
        play.move(-5f, 18f);
        assertEquals(.08f, play.actor.x, EPS);
        assertEquals(.78f, play.actor.y, EPS);
        assertEquals(.33f, original.x, EPS);
        assertEquals(.54f, original.y, EPS);
        assertEquals("lady", play.actor.shape);
        play.flip();
        assertTrue(play.flipped);
        play.flip();
        assertFalse(play.flipped);
    }

    @Test public void stepsFollowTheFacedDirectionAndDoNotJumpOnCompletion() {
        LanternPlay play = new LanternPlay();
        play.move(.50f, .54f);
        play.actor.shape = "scholar";
        play.begin(LanternPlay.Action.STEP);
        play.frame(.50f);
        assertTrue(play.actor.x > .5f);
        play.frame(1);
        float end = play.actor.x;
        assertTrue(end > .57f);
        assertEquals(.54f, play.actor.y, EPS);
        play.flip();
        play.begin(LanternPlay.Action.STEP);
        play.frame(1);
        assertEquals(.5f, play.actor.x, EPS);
    }

    @Test public void aBowReturnsToTheStartingAngleAndResetClearsTheSolo() {
        LanternPlay play = new LanternPlay();
        play.actor.angle = -7;
        play.actor.shape = "warrior";
        play.begin(LanternPlay.Action.BOW);
        play.frame(.55f);
        assertTrue(Math.abs(play.actor.angle + 7f) > 9f);
        assertTrue(play.lift > .25f);
        play.frame(1);
        assertEquals(-7, play.actor.angle, EPS);
        assertEquals(0, play.lift, EPS);
        play.pair = false;
        play.flip();
        play.reset();
        assertTrue(play.pair);
        assertFalse(play.flipped);
        assertEquals(0, play.actor.angle, EPS);
    }

    @Test public void interruptingAFlourishDoesNotLeaveThePuppetSuspended() {
        LanternPlay play = new LanternPlay();
        play.move(.5f, .55f);
        play.begin(LanternPlay.Action.SALUTE);
        play.frame(.46f);
        assertTrue(play.lift > .7f);
        play.stop();
        assertEquals(.55f, play.actor.y, EPS);
        assertEquals(0, play.lift, EPS);
        assertEquals(0, play.actor.angle, EPS);
    }
}
