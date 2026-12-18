package com.yingjian.feiyi.feature.waterfall;

/** One input sample per camera frame or touch tick. Positions are mirrored screen fractions. */
final class CurtainStory {
    enum Act { EXPLORE, PART, BECKON, FINALE }
    // tilt is the sideways lean of the palm, mirrored into screen space.
    record Finger(float x, float y, boolean extended, float tilt) {
        Finger(float x, float y, boolean extended) { this(x,y,extended,0); }
    }

    static final float LIGHT_X = .60f, LIGHT_Y = .49f;
    static final float LIGHT_RX=.085f, LIGHT_RY=.16f;
    static final float JOIN_GAP=.36f, OPEN_GAP=.50f, LEVEL_DELTA=.38f;
    static final float LOWER_Y=.43f, RAISE_Y=.35f;

    Act act = Act.EXPLORE;
    boolean joined, lowered;
    Finger left, right;
    float opening, progress, pullHeight=.5f;
    private float joinedGap;
    private long leftRaised=-1, rightRaised=-1;
    // The last cue survives closing the camera, but never carries into a replay.
    int callingSide=1;
    static final int MAX_SAMPLE_MS = 260;
    long changedAt;
    private long since = -1, previous = -1;

    void reset() {
        restore(Act.EXPLORE, 0);
    }

    void restore(Act next, long now) {
        act = next;
        opening = next.ordinal() >= Act.BECKON.ordinal() ? 1 : 0;
        joined = lowered = false;
        callingSide=1;
        pullHeight=.5f;
        changedAt = now;
        interrupt();
    }

    // Do not count a missing frame, a pause or a change of input mode as a held gesture.
    void interrupt() {
        left=right=null;
        leftRaised=rightRaised=-1;
        resetHold();
    }

    private void resetHold() {
        since = previous = -1;
        progress = 0;
    }

    void accept(Finger a, Finger b, long now) {
        // Touch pointers may arrive in either order. Camera samples already have stable slots.
        if (a!=null && (b!=null ? a.x()>b.x() : a.x()>=.5f)) acceptSides(b,a,now);
        else acceptSides(a,b,now);
    }

    void acceptSides(Finger l,Finger r,long now) {
        if (act == Act.FINALE) return;
        if (now-previous>MAX_SAMPLE_MS || now<previous) interrupt();
        if (l==null && r==null) { interrupt(); return; }
        previous=now;
        left=l;
        right=r;
        Finger a=l!=null ? l : r;
        Finger b=l==null ? null : r;
        switch (act) {
            case EXPLORE -> {
                boolean near = atFalls(a) || atFalls(b);
                if (hold(near, now, 450)) restore(Act.PART, now);
            }
            case PART -> {
                float gap = b == null ? 0 : Math.abs(b.x - a.x);
                boolean level = b != null && Math.abs(b.y - a.y) < LEVEL_DELTA;
                if (!joined) {
                    if (hold(level && gap <= JOIN_GAP, now, 180)) {
                        joined = true;
                        joinedGap=gap;
                        resetHold();
                    }
                } else {
                    if (level) {
                        joinedGap=Math.min(joinedGap,gap);
                        opening=unit((gap-joinedGap)/(OPEN_GAP-joinedGap));
                        pullHeight=(a.y()+b.y())*.5f;
                    }
                    if (hold(level && gap >= OPEN_GAP, now, 270)) restore(Act.BECKON, now);
                }
            }
            case BECKON -> {
                // Both hands must start below the raised zone to avoid an accidental curtain call.
                float highest = b == null ? a.y : Math.min(a.y, b.y);
                if (!lowered) {
                    if (hold(highest >= LOWER_Y, now, 160)) {
                        lowered = true;
                        resetHold();
                    }
                } else {
                    leftRaised=raisedSince(l,leftRaised,now);
                    rightRaised=raisedSince(r,rightRaised,now);
                    long first=leftRaised<0 ? rightRaised : rightRaised<0 ? leftRaised : Math.min(leftRaised,rightRaised);
                    progress=first<0 ? 0 : unit((now-first)/330f);
                    if (progress>=1) {
                        int side=leftRaised==first && rightRaised!=first ? -1 : 1;
                        restore(Act.FINALE,now);
                        callingSide=side;
                    }
                }
            }
            case FINALE -> { }
        }
    }

    // Entry and release use separate boundaries. The animation reads the same latch.
    private static long raisedSince(Finger f,long start,long now) {
        if (f==null || f.y()>=.38f) return -1;
        return start<0 && f.y()<=RAISE_Y ? now : start;
    }

    boolean waving(int side) { return (side<0 ? leftRaised : rightRaised)>=0; }

    boolean engaged(int side) {
        Finger f=side<0 ? left : right;
        if (f==null) return false;
        return switch(act) {
            case EXPLORE -> atFalls(f);
            case PART -> left!=null && right!=null && Math.abs(left.y()-right.y())<LEVEL_DELTA && (joined || progress>0);
            case BECKON -> lowered ? waving(side) : progress>0;
            case FINALE -> false;
        };
    }

    static boolean atFalls(Finger f) {
        if (f == null || !f.extended) return false;
        return Math.hypot((f.x - LIGHT_X)/LIGHT_RX, (f.y - LIGHT_Y)/LIGHT_RY) <= 1;
    }

    private boolean hold(boolean matches, long time, long duration) {
        if (!matches) {
            since = -1;
            progress = 0;
        } else {
            if (since < 0) since = time;
            progress = unit((time - since) / (float) duration);
        }
        return progress >= 1;
    }

    static float unit(float v) {
        return Math.max(0, Math.min(1, v));
    }
}
