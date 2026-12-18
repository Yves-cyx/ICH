package com.yingjian.feiyi.feature.waterfall;

import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;

/** Hands drive the first three scenes. The final cues follow the same clock as the puppets. */
final class StageScore {
    enum Cue { JOINT, PROBE, GRIP, OPEN, CALL, CHATTER, LEAP, CHEER, BOW, SEAL }
    private static final Cue[] CUES=Cue.values();

    interface Output {
        void hit(Cue cue);
        void mix(float water,float music);
        void restart();
    }

    private final Output out;
    private Act last;
    private boolean gripped;
    private Finger left,right;
    private float lastTick,previousAge;
    private int hits;

    StageScore(Output out) { this.out=out; }

    void reset() {
        last=null;
        left=right=null;
        gripped=false;
        previousAge=0;
        out.restart();
    }

    int advance(CurtainStory story,PuppetRig.Controls pose,CurtainFlow flow,float time) {
        hits=0;
        Act act=story.act;
        float age=pose.actAge;
        if (act!=last) {
            if (last!=null) {
                switch (act) {
                    case PART -> hit(Cue.PROBE);
                    case BECKON -> hit(Cue.OPEN);
                    case FINALE -> hit(Cue.CALL);
                    case EXPLORE -> { }
                }
            }
            // Recreating the activity during a lesson starts at the settled curtain call.
            if (last==null) gripped=story.joined;
            previousAge=last==null ? age : 0;
            lastTick=time;
            left=right=null;
            last=act;
        }
        if (act==Act.FINALE) {
            cue(age,CurtainCall.Role.SCOUT.enter+.16f,Cue.CHATTER);
            cue(age,CurtainCall.Role.LEAPER.jumpStart(),Cue.LEAP);
            cue(age,CurtainCall.Role.STRAGGLER.enter+.24f,Cue.CHEER);
            cue(age,CurtainCall.SALUTE,Cue.BOW);
            cue(age,CurtainCall.SEAL,Cue.SEAL);
            previousAge=age;
        } else {
            if (story.joined && !gripped) {
                hit(Cue.GRIP);
                lastTick=time;
            }
            gripped=story.joined;
            // Accumulate actual travel, never the puppet's idle sway or its return after loss.
            if (time-lastTick>=.20f && (moved(left,story.left) || moved(right,story.right))) {
                hit(Cue.JOINT);
                lastTick=time;
                left=right=null;
            }
            if (left==null || story.left==null) left=story.left;
            if (right==null || story.right==null) right=story.right;
        }

        mix(out,act,age,flow);
        return hits;
    }

    static void mix(Output out,Act act,float age,CurtainFlow flow) {
        float water=.26f-.15f*flow.opening+.19f*flow.spray;
        float music=act==Act.EXPLORE ? .51f : .40f;
        if (act==Act.FINALE) {
            water=.075f;
            music=.12f+.17f*CurtainCall.ease((age-CurtainCall.SEAL-1)/2);
        }
        out.mix(water,music);
    }

    private void cue(float age,float mark,Cue cue) {
        if (previousAge<mark && age>=mark) hit(cue);
    }

    private void hit(Cue cue) {
        hits|=1<<cue.ordinal();
        out.hit(cue);
    }

    static void replayHits(Output out,int mask) {
        if (mask==0) return;
        for (Cue cue:CUES) {
            if ((mask & (1<<cue.ordinal()))!=0) out.hit(cue);
        }
    }

    private static boolean moved(Finger from,Finger to) {
        if (from==null || to==null) return false;
        float x=from.x()-to.x(), y=from.y()-to.y();
        return x*x+y*y>.105f*.105f;
    }
}
