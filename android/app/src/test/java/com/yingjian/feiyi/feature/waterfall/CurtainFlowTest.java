package com.yingjian.feiyi.feature.waterfall;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;

public final class CurtainFlowTest {
    private final CurtainStory story=new CurtainStory();
    private final CurtainFlow flow=new CurtainFlow();

    @Test public void theFirstPullBendsTheWaterTowardTheHandsAndReleasesSpray() {
        story.restore(Act.PART,0);
        story.joined=true;
        story.opening=.22f;
        story.pullHeight=.26f;
        flow.advance(story,.016f);
        assertTrue(flow.opening>0 && flow.opening<.22f);
        assertTrue(flow.focus<330);
        assertTrue(flow.spray>0);
        for(int i=0;i<100;i++) flow.advance(story,.016f);
        assertEquals(.22f,flow.opening,.001);
        assertTrue(flow.spray<.01f);
    }

    @Test public void finalBurstSettlesAndReplayStartsWithJoinedWater() {
        story.restore(Act.PART,0);
        flow.advance(story,.06f);
        story.restore(Act.BECKON,600);
        flow.advance(story,.06f);
        assertTrue(flow.burst>0);
        for(int i=0;i<50;i++) flow.advance(story,.06f);
        assertEquals(1,flow.opening,.001);
        assertEquals(0,flow.burst,.001);
        story.reset();
        flow.advance(story,.016f);
        assertEquals(0,flow.opening,0);
        assertEquals(0,flow.spray,0);
    }
}
