package com.yingjian.feiyi.feature.waterfall;

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import java.util.List;

import static com.yingjian.feiyi.feature.waterfall.CurtainStory.Finger;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.unit;

/** A screen-space snapshot. No camera frame or model objects cross into the view. */
final class TrackedHand {
    static final int COUNT = 21, INDEX_TIP = 8;
    private final float[] xy = new float[COUNT*2];
    final float aspect;
    final Finger finger;

    TrackedHand(List<NormalizedLandmark> points, int width, int height) {
        aspect = (float) width / height;
        for (int i=0; i<COUNT; i++) {
            var point = points.get(i);
            xy[2*i] = unit(1f-point.x());
            xy[2*i+1] = unit(point.y());
        }

        // Use the unclipped vectors to preserve the gesture near a camera edge.
        var tip = points.get(INDEX_TIP);
        var knuckle = points.get(5);
        var middle = points.get(6);
        float dx = tip.x() - knuckle.x(), dy = tip.y() - knuckle.y();
        float bendX = middle.x() - knuckle.x(), bendY = middle.y() - knuckle.y();
        boolean straight = dx * bendX + dy * bendY > 1.45f * (bendX * bendX + bendY * bendY);
        var wrist = points.get(0);
        var palm = points.get(9);
        float across = (wrist.x() - palm.x()) * width;
        float rise = (wrist.y() - palm.y()) * height;
        float tilt = across / Math.max(1f,(float)Math.hypot(across,rise));
        finger = new Finger(x(INDEX_TIP),y(INDEX_TIP),straight,tilt);
    }

    float x(int i) { return xy[2*i]; }
    float y(int i) { return xy[2*i+1]; }
}
