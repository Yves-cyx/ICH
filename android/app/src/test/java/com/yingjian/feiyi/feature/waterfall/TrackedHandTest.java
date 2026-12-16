package com.yingjian.feiyi.feature.waterfall;

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public final class TrackedHandTest {
    private static final float EPS = 1e-5f;

    private static List<NormalizedLandmark> points() {
        List<NormalizedLandmark> points = new ArrayList<>();
        for (int i=0; i<21; i++) points.add(NormalizedLandmark.create(i/25f,.7f,0));
        points.set(0, NormalizedLandmark.create(.55f,.8f,0));
        points.set(5, NormalizedLandmark.create(.4f,.6f,0));
        points.set(6, NormalizedLandmark.create(.4f,.45f,0));
        points.set(8, NormalizedLandmark.create(.4f,.25f,0));
        points.set(9, NormalizedLandmark.create(.4f,.6f,0));
        return points;
    }

    @Test public void allLandmarksMirrorOnceAndFollowTheSameIndexAsThePuppet() {
        var points = points();
        TrackedHand hand = new TrackedHand(points,640,480);
        for (int i=0; i<21; i++) {
            assertEquals(1-points.get(i).x(),hand.x(i),EPS);
            assertEquals(points.get(i).y(),hand.y(i),EPS);
        }
        assertEquals(hand.x(8),hand.finger.x(),EPS);
        assertEquals(hand.y(8),hand.finger.y(),EPS);
        assertTrue(hand.finger.extended());
        assertEquals(Math.sqrt(.5),hand.finger.tilt(),EPS);
        assertEquals(4f/3,hand.aspect,EPS);
    }

    @Test public void handsAreIndependentAndCurlingChangesOnlyTheNewSample() {
        var points = points();
        TrackedHand first = new TrackedHand(points,640,480);
        points.set(8,NormalizedLandmark.create(.87f,.59f,0));
        TrackedHand second = new TrackedHand(points,640,480);
        points.clear();
        assertEquals(.6f,first.x(8),EPS);
        assertEquals(.13f,second.x(8),EPS);
        assertTrue(first.finger.extended());
        assertFalse(second.finger.extended());
    }

    @Test public void edgeLandmarksStayInThePanel() {
        var points = points();
        points.set(8,NormalizedLandmark.create(-.04f,1.12f,0));
        points.set(12,NormalizedLandmark.create(1.01f,-.07f,0));
        TrackedHand hand = new TrackedHand(points,1280,720);
        assertEquals(1,hand.x(8),EPS);
        assertEquals(1,hand.y(8),EPS);
        assertEquals(0,hand.x(12),EPS);
        assertEquals(0,hand.y(12),EPS);
        assertEquals(16f/9,hand.aspect,EPS);
    }
}
