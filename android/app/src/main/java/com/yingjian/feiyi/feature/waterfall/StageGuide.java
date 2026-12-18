package com.yingjian.feiyi.feature.waterfall;

import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;
import static com.yingjian.feiyi.feature.waterfall.StageGuide.Tip.*;

/** Reads the same live fingers as the story. Never advances a scene or changes its hold time. */
final class StageGuide {
    enum Tip { NONE, FRAME, STRAIGHTEN, LEFT, RIGHT, UP, DOWN, TOUCH_LIGHT,
        SECOND, LEVEL, CLOSER, WIDER, LOWER, HIGHER }

    private static final long WAIT_MS=2400;
    private Tip pending=NONE;
    private Act scene;
    private boolean hands;
    private long since;
    private float remaining,best;

    void reset() {
        pending=NONE;
        scene=null;
    }

    Tip sample(CurtainStory story,boolean camera,long now) {
        remaining=0;
        Tip next=diagnose(story,camera);
        // A change of task or meaningful movement towards the target gets a fresh quiet period.
        if (next==NONE || next!=pending || scene!=story.act || hands!=camera ||
                now<since || remaining<best-.045f) {
            scene=story.act;
            hands=camera;
            pending=next;
            since=now;
            best=remaining;
        }
        return now-since>=WAIT_MS ? pending : NONE;
    }

    private Tip diagnose(CurtainStory s,boolean camera) {
        if (s.act==Act.FINALE || s.progress>0) return NONE;
        Finger a=s.left!=null ? s.left : s.right;
        Finger b=s.left==null ? null : s.right;
        if (a==null) return camera ? FRAME : NONE;
        switch (s.act) {
            case EXPLORE -> {
                if (atFalls(a) || atFalls(b)) return NONE;
                if (b!=null && b.extended() && (!a.extended() || distance(b)<distance(a))) a=b;
                if (camera && !a.extended()) return STRAIGHTEN;
                remaining=distance(a);
                if (!camera) return TOUCH_LIGHT;
                float dx=(a.x()-LIGHT_X)/LIGHT_RX, dy=(a.y()-LIGHT_Y)/LIGHT_RY;
                if (Math.abs(dx)>Math.abs(dy)) return dx<0 ? RIGHT : LEFT;
                return dy<0 ? DOWN : UP;
            }
            case PART -> {
                if (b==null) return SECOND;
                remaining=Math.abs(a.y()-b.y());
                if (remaining>=LEVEL_DELTA) return LEVEL;
                float gap=Math.abs(a.x()-b.x());
                remaining=s.joined ? OPEN_GAP-gap : gap-JOIN_GAP;
                if (remaining<=0) return NONE;
                return s.joined ? WIDER : CLOSER;
            }
            case BECKON -> {
                if (s.waving(-1) || s.waving(1)) return NONE;
                float y=b==null ? a.y() : Math.min(a.y(),b.y());
                remaining=s.lowered ? y-RAISE_Y : LOWER_Y-y;
                if (remaining<=0) return NONE;
                return s.lowered ? HIGHER : LOWER;
            }
            default -> { return NONE; }
        }
    }

    private static float distance(Finger f) {
        return (float)Math.hypot(f.x()-LIGHT_X,f.y()-LIGHT_Y);
    }
}
