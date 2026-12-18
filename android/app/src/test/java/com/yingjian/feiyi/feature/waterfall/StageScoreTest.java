package com.yingjian.feiyi.feature.waterfall;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;
import static com.yingjian.feiyi.feature.waterfall.StageScore.Cue.*;

public final class StageScoreTest implements StageScore.Output {
    private final CurtainStory story=new CurtainStory();
    private final CurtainFlow water=new CurtainFlow();
    private final PuppetRig.Controls pose=new PuppetRig.Controls();
    private final List<StageScore.Cue> notes=new ArrayList<>();
    private final StageScore score=new StageScore(this);
    private float waterLevel, musicLevel;
    private int restarts;

    @Override public void hit(StageScore.Cue cue) { notes.add(cue); }
    @Override public void mix(float water,float music) { waterLevel=water; musicLevel=music; }
    @Override public void restart() { restarts++; }

    private void frame(float now) {
        pose.update(story,now,.5f);
        score.advance(story,pose,water,now);
    }

    @Test public void changesPlayOnceEvenIfAFrameIsRedrawn() {
        frame(0);
        story.restore(Act.PART,500);
        frame(.5f);
        frame(.6f);
        story.joined=true;
        frame(.8f);
        frame(.8f);
        story.restore(Act.BECKON,1200);
        frame(1.2f);
        frame(1.3f);
        assertEquals(List.of(PROBE,GRIP,OPEN),notes);
    }

    @Test public void motionClicksAreThrottledAndNeverFollowAnAbsentHand() {
        story.right=new Finger(.6f,.7f,true);
        frame(0);
        story.right=new Finger(.607f,.697f,true);
        frame(.3f);
        story.right=new Finger(.76f,.32f,true);
        frame(.5f);
        story.right=new Finger(.69f,.55f,true);
        frame(.54f);
        story.interrupt();
        frame(.8f);
        story.right=new Finger(.8f,.27f,true);
        frame(1.6f);
        frame(2.1f);
        assertEquals(List.of(JOINT),notes);
    }

    @Test public void finaleFollowsTheActorsAcrossSkippedFramesAndReplays() {
        for(int take=0;take<2;take++){
            story.restore(Act.BECKON,0);
            frame(0);
            story.restore(Act.FINALE,200);
            frame(.2f);
            frame(.85f);
            frame(3.1f);
            frame(5.5f);
            frame(7.4f);
            frame(9);
            assertEquals(List.of(CALL,CHATTER,LEAP,CHEER,BOW,SEAL),notes);
            notes.clear();
            story.reset();
            pose.reset();
            score.reset();
        }
        assertEquals(2,restarts);
    }

    @Test public void waterfallSwellsDuringPullAndRecedesInTheCave() {
        frame(0);
        float quiet=waterLevel,theme=musicLevel;
        story.restore(Act.PART,200);
        water.opening=.4f;
        water.spray=1;
        frame(.2f);
        assertTrue(waterLevel>quiet);
        story.restore(Act.FINALE,900);
        water.opening=1;
        water.spray=0;
        frame(.9f);
        assertTrue(waterLevel>0 && waterLevel<quiet);
        assertTrue(musicLevel<theme);
    }

    @Test public void restoringALessonKeepsTheFinalPoseWithoutReplayingTheScore() {
        story.restore(Act.FINALE,1000);
        pose.restoreEnding(story);
        frame(0);
        frame(.1f);
        assertTrue(pose.actAge>=CurtainCall.LESSON_AT);
        assertEquals(1271,pose.bodyX,.1f);
        assertEquals(.71f,pose.feet.scale,.001f);
        assertTrue(notes.isEmpty());
    }

    @Test public void rodLessonFollowsTheCallingHandWithoutChangingTheStory() {
        var sketch=new PuppetRig.Controls();
        ShadowLesson.RODS.pose(sketch,-1,1.6f);
        assertTrue(sketch.left.y<sketch.right.y);
        ShadowLesson.RODS.pose(sketch,1,1.6f);
        assertTrue(sketch.left.y>sketch.right.y);
        assertEquals(ShadowLesson.JOINTS,ShadowLesson.RODS.next());
        assertEquals(ShadowLesson.LIGHT,ShadowLesson.JOINTS.next());
        assertNull(ShadowLesson.LIGHT.next());
        assertEquals(Act.EXPLORE,story.act);
    }

    @Test public void leftHandCueOutlivesCameraAndResetsOnReplay() {
        story.restore(Act.BECKON,0);
        story.lowered=true;
        var raised=new Finger(.22f,.24f,true);
        for(int i=0;i<=350;i+=50) story.accept(raised,null,i);
        story.interrupt();
        assertEquals(Act.FINALE,story.act);
        assertEquals(-1,story.callingSide);
        frame(1);
        frame(1.3f);
        assertTrue(pose.lookingBack);
        assertTrue(pose.left.y<pose.right.y);
        story.reset();
        pose.reset();
        assertFalse(pose.lookingBack);
        assertEquals(1,story.callingSide);
    }

    @Test public void followersHaveSeparateCuesAndFaceTheKingWhenBowing() {
        var f=new CurtainCall.Follower();
        assertFalse(f.pose(CurtainCall.Role.SCOUT,.25f));
        f.pose(CurtainCall.Role.LEAPER,2.33f);
        assertTrue(f.lift>100);
        f.pose(CurtainCall.Role.LOOKOUT,2.14f);
        float waitX=f.x;
        f.pose(CurtainCall.Role.LOOKOUT,2.43f);
        assertEquals(waitX,f.x,.01f);
        assertEquals(0,f.lift,.01f);
        for(var role:CurtainCall.Role.values()) {
            assertTrue(f.pose(role,6.7f));
            assertEquals(f.x>1271,f.faceLeft);
            assertEquals(0,f.lift,.01f);
            assertTrue(f.lean>25);
        }
    }
}
