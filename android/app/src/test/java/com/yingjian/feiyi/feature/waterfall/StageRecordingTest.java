package com.yingjian.feiyi.feature.waterfall;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;
import static com.yingjian.feiyi.feature.waterfall.StageScore.Cue.*;

public final class StageRecordingTest implements StageScore.Output {
    private final StageRecording take=new StageRecording();
    private final CurtainStory story=new CurtainStory();
    private final PuppetRig.Controls pose=new PuppetRig.Controls();
    private final CurtainFlow water=new CurtainFlow();
    private final List<StageScore.Cue> hits=new ArrayList<>();
    private float waterGain,musicGain;
    private final StageScore score=new StageScore(this);

    @Override public void hit(StageScore.Cue cue) { hits.add(cue); }
    @Override public void mix(float water,float music) { waterGain=water; musicGain=music; }
    @Override public void restart() {}

    private void record(long elapsed,float time) {
        int cues=score.advance(story,pose,water,time);
        take.capture(elapsed,time,story,pose,water,cues);
    }

    private void start() {
        story.left=new Finger(.23f,.34f,true);
        pose.left.move(-135,-178,21,true,1);
        pose.right.move(165,-33,-11,false,1);
        pose.feet.leftLift=14;
        pose.headPitch=-13;
        record(30000,30);
    }

    private void finish() {
        story.restore(Act.FINALE,0);
        pose.actAge=0;
        record(100,31);
        pose.actAge=CurtainCall.LESSON_AT;
        record(7300,38.3f);
    }

    @Test public void waitBeforeFirstMoveAndTimeOnTheEndScreenAreNotRecorded() {
        for(int i=0;i<120;i++) record(1000,i);
        assertEquals(0,take.size());
        assertFalse(take.play());
        start();
        assertFalse(take.play());
        finish();
        assertTrue(take.ready());
        int frames=take.size();
        record(60000,100);
        assertEquals(frames,take.size());
        assertTrue(take.play());
        assertFalse(take.play());
        var player=take.playback();
        assertFalse(player.advance(0,this));
        assertEquals(Act.EXPLORE,player.act);
        assertEquals(30,player.time,.001);
        assertFalse(player.advance(7399,this));
        assertTrue(player.advance(1,this));
        assertEquals(Act.FINALE,player.act);
        assertTrue(player.pose.actAge>=CurtainCall.LESSON_AT);
    }

    @Test public void savesActualPoseAndInterpolatesBetweenScreenFrames() {
        start();
        pose.left.move(-205,-78,-9,false,1);
        pose.right.move(225,-183,17,true,1);
        pose.feet.leftLift=2;
        pose.headPitch=7;
        water.focus=420;
        water.opening=.8f;
        water.spray=.2f;
        record(100,30.1f);
        finish();
        pose.reset();
        water.opening=0;
        take.play();
        var player=take.playback();
        player.advance(50,this);
        assertEquals(-170,player.pose.left.x,.01);
        assertEquals(-128,player.pose.left.y,.01);
        assertEquals(195,player.pose.right.x,.01);
        assertEquals(6,player.pose.left.turn,.01);
        assertEquals(-3,player.pose.headPitch,.01);
        assertEquals(8,player.pose.feet.leftLift,.01);
        assertTrue(player.pose.left.point);
        assertEquals(.4,player.water.opening,.01);
        assertEquals(375,player.water.focus,.01);
        assertEquals(.219,waterGain,.002);
        assertEquals(.51,musicGain,.002);
        player.advance(50,this);
        assertFalse(player.pose.left.point);
        assertEquals(-205,player.pose.left.x,.01);
        assertEquals(735,pose.bodyX,.001);
        assertEquals(Act.FINALE,story.act);
    }

    @Test public void skippedFramesDeliverCuesOnceInOrderOnEveryViewing() {
        start();
        story.left=new Finger(.55f,.66f,true);
        record(250,30.25f);
        story.restore(Act.PART,0);
        record(10,30.26f);
        story.joined=true;
        record(10,30.27f);
        story.restore(Act.BECKON,0);
        record(10,30.28f);
        finish();
        var expected=List.of(JOINT,PROBE,GRIP,OPEN,CALL,CHATTER,LEAP,CHEER,BOW,SEAL);
        assertEquals(expected,hits);
        for(int i=0;i<2;i++) {
            hits.clear();
            assertTrue(take.play());
            var player=take.playback();
            assertFalse(player.advance(265,this));
            assertEquals(List.of(JOINT,PROBE),hits);
            player.advance(0,this);
            assertEquals(2,hits.size());
            assertTrue(player.advance(12000,this));
            assertEquals(expected,hits);
            take.stop();
        }
    }

    @Test public void cancelPreservesTheTakeButANewPerformanceClearsIt() {
        start();
        finish();
        take.play();
        take.playback().advance(50,this);
        take.stop();
        assertNull(take.playback());
        assertTrue(take.play());
        take.playback().advance(0,this);
        assertEquals(-135,take.playback().pose.left.x,.01);
        take.clear();
        assertFalse(take.ready());
        assertFalse(take.play());
        assertNull(take.playback());
        assertEquals(0,take.size());
        record(500,40);
        assertFalse(take.ready());
    }

    @Test public void aLongPerformanceKeepsItsBeginningLandmarksAndEndingWithinBudget() {
        start();
        for(int i=1;i<=45000;i++) {
            pose.left.x=-156+i%18;
            record(40,30+i*.04f);
        }
        story.restore(Act.PART,0);
        record(40,1830.04f);
        finish();
        assertTrue(take.size()<=StageRecording.MAX_FRAMES);
        assertTrue(take.play());
        var player=take.playback();
        hits.clear();
        player.advance(0,this);
        assertEquals(-135,player.pose.left.x,.01);
        assertTrue(player.advance(1900000,this));
        assertTrue(hits.contains(PROBE));
        assertEquals(SEAL,hits.get(hits.size()-1));
    }

    @Test public void rebuildingTheViewMidFinaleKeepsOneContinuousCurtainCall() {
        start();
        story.restore(Act.FINALE,500);
        story.callingSide=-1;
        StageScore active=score;
        for (int step=0;step<=75;step++) {
            float time=30.1f+step*.1f;
            if (step==35) active=new StageScore(this);
            pose.update(story,time,1);
            water.advance(story,.1f);
            take.capture(100,time,story,pose,water,active.advance(story,pose,water,time));
        }
        List<StageScore.Cue> sequence=List.of(CALL,CHATTER,LEAP,CHEER,BOW,SEAL);
        assertEquals(sequence,hits);
        hits.clear();
        assertTrue(take.play());
        var player=take.playback();
        player.advance(400,this);
        assertTrue(player.pose.lookingBack);
        assertTrue(player.pose.left.y<player.pose.right.y);
        player.advance(8000,this);
        assertEquals(sequence,hits);
        assertEquals(CurtainCall.KING_X,player.pose.bodyX,.1f);
    }


    @Test public void onlyWatchingTheWholePlayOpensTheMovieChoices() {
        assertFalse(take.offerMovie());
        start();
        finish();
        assertFalse(take.offerMovie());
        take.play();
        take.playback().advance(7399,this);
        take.stop();
        assertFalse(take.offerMovie());
        take.play();
        take.playback().advance(7400,this);
        take.stop();
        assertTrue(take.offerMovie());
        take.dismissMovie();
        assertFalse(take.offerMovie());
        take.play();
        take.playback().advance(8000,this);
        take.stop();
        take.clear();
        assertFalse(take.offerMovie());
    }

    @Test public void backgroundExportCannotChangeTheTakeOrLoseItsFramesOnReset() {
        start();
        finish();
        take.play();
        take.playback().advance(7500,this);
        take.stop();
        var movie=take.movie();
        assertEquals(7400,movie.durationMs());
        assertNull(take.playback());
        take.clear();
        hits.clear();
        assertFalse(movie.advance(0,this));
        assertEquals(Act.EXPLORE,movie.act);
        assertTrue(movie.advance(7400,this));
        assertEquals(Act.FINALE,movie.act);
        assertEquals(SEAL,hits.get(hits.size()-1));
        int count=hits.size();
        assertTrue(movie.advance(1250,this));
        assertEquals(count,hits.size());
    }

    @Test public void aRestoredGripIsNotAnotherBeat() {
        start();
        story.restore(Act.PART,100);
        record(100,30.1f);
        story.joined=true;
        record(200,30.3f);
        new StageScore(this).advance(story,pose,water,30.3f);
        assertEquals(List.of(PROBE,GRIP),hits);
    }
}
