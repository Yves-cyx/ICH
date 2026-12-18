package com.yingjian.feiyi.feature.waterfall;

import java.util.ArrayList;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.Act;
import static com.yingjian.feiyi.feature.waterfall.PuppetRig.*;

/** One performance. Only stage geometry, clocks and score cues survive each rendered frame. */
final class StageRecording {
    static final int MAX_FRAMES=8192;
    private static final int SAMPLE_MS=33;
    private static final int JOINT=1<<StageScore.Cue.JOINT.ordinal();
    private final ArrayList<Frame> frames=new ArrayList<>();
    private long elapsed,interval=SAMPLE_MS;
    private boolean sealed,watched;
    private Playback playback;

    boolean ready() { return sealed; }
    int size() { return frames.size(); }
    Playback playback() { return playback; }

    void clear() {
        stop();
        watched=false;
        frames.clear();
        elapsed=0;
        interval=SAMPLE_MS;
        sealed=false;
    }

    void capture(long deltaMs,float time,CurtainStory story,Controls pose,CurtainFlow water,int hits) {
        if (sealed) return;
        if (frames.isEmpty()) {
            // Exclude setup, permission prompts and a restored ending without a recording.
            if (story.act!=Act.EXPLORE || (story.left==null && story.right==null)) return;
        } else {
            elapsed+=deltaMs;
        }
        Frame last=frames.isEmpty() ? null : frames.get(frames.size()-1);
        boolean end=story.act==Act.FINALE && pose.actAge>=CurtainCall.LESSON_AT;
        boolean landmark=last==null || last.act!=story.act || end || (hits & ~JOINT)!=0;
        if (!landmark && elapsed-last.at<interval && (hits==0 || interval>200)) return;
        if (frames.size()>=MAX_FRAMES) compact();
        frames.add(new Frame(elapsed,time,story.act,pose,water,hits,landmark));
        sealed=end;
    }

    // Very long scenes progressively sample less often. Always keep the entrance, act
    // boundaries, dramatic cues and curtain call, instead of dropping the start of the play.
    private void compact() {
        int write=0;
        for (int i=0;i<frames.size();i++) {
            Frame f=frames.get(i);
            if ((i&1)==0 || f.landmark) frames.set(write++,f);
        }
        frames.subList(write,frames.size()).clear();
        interval*=2;
    }

    boolean play() {
        if (!sealed || playback!=null) return false;
        watched=false;
        playback=new Playback(frames);
        return true;
    }

    void stop() {
        watched=playback!=null && playback.cursor==frames.size()-1;
        playback=null;
    }

    boolean offerMovie() { return watched; }
    void dismissMovie() { watched=false; }

    Playback movie() {
        if (!watched) throw new IllegalStateException("Watch the complete recording first");
        // Frames are immutable. Give the worker its own cursor and list so resetting the
        // stage cannot affect an export which is still closing its codecs.
        return new Playback(new ArrayList<>(frames));
    }

    /** Never holds a view, camera or audio service. Safe across an activity recreation. */
    static final class Playback {
        private final ArrayList<Frame> frames;

        private Playback(ArrayList<Frame> frames) { this.frames=frames; }

        long durationMs() { return frames.get(frames.size()-1).at; }

        final Controls pose=new Controls();
        final CurtainFlow water=new CurtainFlow();
        Act act;
        float time;
        private int cursor=-1;
        private long position;

        boolean advance(long deltaMs,StageScore.Output out) {
            position+=deltaMs;
            // Every cue crossed since the previous draw fires once, even on a slow device.
            while (cursor+1<frames.size() && frames.get(cursor+1).at<=position) {
                StageScore.replayHits(out,frames.get(++cursor).hits);
            }
            Frame a=frames.get(cursor);
            boolean done=cursor==frames.size()-1;
            Frame b=done ? a : frames.get(cursor+1);
            float u=done || a.act!=b.act ? 0 : (float)(position-a.at)/(b.at-a.at);
            time=lerp(a.time,b.time,u);
            act=a.act;
            a.render(b,u,pose,water);
            StageScore.mix(out,act,pose.actAge,water);
            return done;
        }
    }

    private static float lerp(float a,float b,float u) { return a+(b-a)*u; }

    private record Hand(float x,float y,float turn,boolean point) {
        Hand(Target target) { this(target.x,target.y,target.turn,target.point); }

        void render(Hand b,float u,Target target) {
            target.x=lerp(x,b.x,u);
            target.y=lerp(y,b.y,u);
            target.turn=lerp(turn,b.turn,u);
            target.point=point;
        }
    }

    private static final class Frame {
        final long at;
        final float time,age;
        final Act act;
        final int hits;
        final boolean landmark,lookingBack;
        final Hand left,right;
        final float bodyX,drop,lean,waist,headPitch;
        final float scale,leftX,rightX,leftLift,rightLift,leftFloor,rightFloor;
        final float opening,spray,burst,focus;

        Frame(long at,float time,Act act,Controls pose,CurtainFlow flow,int hits,boolean landmark) {
            this.at=at;
            this.time=time;
            this.act=act;
            this.hits=hits;
            this.landmark=landmark;
            age=pose.actAge;
            lookingBack=pose.lookingBack;
            left=new Hand(pose.left);
            right=new Hand(pose.right);
            bodyX=pose.bodyX;
            drop=pose.drop;
            lean=pose.lean;
            waist=pose.waist;
            headPitch=pose.headPitch;
            Footwork feet=pose.feet;
            scale=feet.scale;
            leftX=feet.leftX;
            rightX=feet.rightX;
            leftLift=feet.leftLift;
            rightLift=feet.rightLift;
            leftFloor=feet.leftFloor;
            rightFloor=feet.rightFloor;
            opening=flow.opening;
            spray=flow.spray;
            burst=flow.burst;
            focus=flow.focus;
        }

        void render(Frame b,float u,Controls pose,CurtainFlow water) {
            pose.actAge=lerp(age,b.age,u);
            pose.lookingBack=lookingBack;
            left.render(b.left,u,pose.left);
            right.render(b.right,u,pose.right);
            pose.bodyX=lerp(bodyX,b.bodyX,u);
            pose.drop=lerp(drop,b.drop,u);
            pose.lean=lerp(lean,b.lean,u);
            pose.waist=lerp(waist,b.waist,u);
            pose.headPitch=lerp(headPitch,b.headPitch,u);
            Footwork feet=pose.feet;
            feet.x=pose.bodyX;
            feet.scale=lerp(scale,b.scale,u);
            feet.leftX=lerp(leftX,b.leftX,u);
            feet.rightX=lerp(rightX,b.rightX,u);
            feet.leftLift=lerp(leftLift,b.leftLift,u);
            feet.rightLift=lerp(rightLift,b.rightLift,u);
            feet.leftFloor=lerp(leftFloor,b.leftFloor,u);
            feet.rightFloor=lerp(rightFloor,b.rightFloor,u);
            water.opening=lerp(opening,b.opening,u);
            water.spray=lerp(spray,b.spray,u);
            water.burst=lerp(burst,b.burst,u);
            water.focus=lerp(focus,b.focus,u);
        }
    }
}
