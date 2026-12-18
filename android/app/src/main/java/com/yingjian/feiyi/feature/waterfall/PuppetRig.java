package com.yingjian.feiyi.feature.waterfall;

import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;
import static com.yingjian.feiyi.feature.waterfall.CurtainCall.beat;

/** All targets use the hip as their origin. Lengths are in unscaled stage units. */
final class PuppetRig {
    static final float SCALE = 1.15f, HAND = 54f, SOLE = 142f;
    static final float LIGHT_PX = 1860*LIGHT_X, LIGHT_PY = 846*LIGHT_Y;

    // The two circles intersect at the elbow (or knee). The side selects the bend.
    static class Chain {
        final float x, y;
        final int side;
        float midX, midY, endX, endY;

        Chain(int side, float x, float y) {
            this.side=side;
            this.x=x;
            this.y=y;
        }

        void reach(float tx,float ty,float first,float second,int bend) {
            float dx=tx-x, dy=ty-y;
            float length=(float)Math.hypot(dx,dy);
            float ux=length<.001f?side:dx/length, uy=length<.001f?0:dy/length;
            float d=Math.max(34,Math.min(length,first+second-.1f));
            float along=(first*first-second*second+d*d)/(2*d);
            float across=bend*(float)Math.sqrt(Math.max(0,first*first-along*along));
            midX=x+ux*along-uy*across;
            midY=y+uy*along+ux*across;
            endX=x+ux*d;
            endY=y+uy*d;
        }
    }

    static final class Arm extends Chain {
        float handAngle;

        Arm(int side) { super(side,42*side,-128); }

        void aim(float tipX,float tipY,float turnDegrees) {
            float outward=Math.max(1,(tipX-x)*side);
            handAngle=(float)(Math.atan2(tipY-y,outward)+Math.toRadians(turnDegrees));
            // Keep the wrist outside the chest, even when the two fingers meet.
            float dx=side*Math.max(8,outward-HAND*(float)Math.cos(handAngle));
            float dy=tipY-y-HAND*(float)Math.sin(handAngle);
            // Ease into the last 12 units before the elbow would straighten.
            float d=(float)Math.hypot(dx,dy);
            float k=d<=142 ? 1 : (154-12*(float)Math.exp((142-d)/12))/d;
            reach(x+dx*k,y+dy*k,78,76,side);
            // The finger can turn relative to the rod, without folding back over its sleeve.
            float forearm=(float)Math.atan2(endY-midY,side*(endX-midX));
            handAngle=Math.max(forearm-.85f,Math.min(forearm+.85f,handAngle));
        }
    }

    static final class Leg extends Chain {
        Leg(int side) { super(side,20*side,0); }

        void step(float stride) {
            step(stride,0);
        }

        void step(float stride,float bend) {
            float lift=Math.max(0,side*stride);
            // Both boots face right. A forward knee and a separate ankle keep the sole flat.
            float ankleX=side<0 ? -60-17*stride : 49+28*stride;
            reach(ankleX,SOLE-18-23*lift-bend,73,65,-1);
        }
    }

    static final class Target {
        float x,y,turn,wave;
        private float lastSeen;
        boolean point;

        void reset(float tx,float ty,float degrees) {
            lastSeen=Float.NEGATIVE_INFINITY;
            wave=0;
            move(tx,ty,degrees,false,1);
        }

        void move(float tx,float ty,float degrees,boolean pointing,float ease) {
            x+=(tx-x)*ease;
            y+=(ty-y)*ease;
            // The wrist reacts sooner than the heavier sleeve.
            turn+=(degrees-turn)*(1-(1-ease)*(1-ease));
            point=pointing;
        }

        void steer(int side,Finger input,Act act,boolean waving,float t,float ease) {
            if (input==null) {
                wave=0;
                if (t-lastSeen<.5f) return;
                float breath=3*(float)Math.sin(t*2.4+side);
                if (act==Act.EXPLORE && !Float.isFinite(lastSeen)) {
                    move(side<0 ? -176 : 198,(side<0 ? -41 : -139)+breath,-16,false,ease);
                } else {
                    move(side*118,55+breath,-4,false,ease*.32f);
                }
                return;
            }
            lastSeen=t;
            wave+=((waving ? 1 : 0)-wave)*ease;
            float reach=act==Act.EXPLORE && side>0
                    ? 128+112*unit((input.x()-.25f)/.38f)
                    : 112+129*unit(side*(input.x()-.5f)/.27f);
            float y=-318+390*unit((input.y()-.13f)/.70f);
            float turn=side*input.tilt()*22-12;
            reach-=(reach-Math.min(145,reach))*wave;
            turn+=wave*19*(float)Math.sin(t*12);
            move(side*reach,y,turn,act==Act.EXPLORE && input.extended(),ease);
        }
    }

    static final class Controls {
        final Target left=new Target(), right=new Target();
        final Footwork feet=new Footwork();
        float bodyX, drop, lean, waist, headPitch, actAge;
        boolean lookingBack;
        private float bend, actStart;
        private long lastCue;
        private Act lastAct;

        Controls() { reset(); }

        void reset() {
            feet.reset(735);
            bodyX=feet.x;
            bend=drop=lean=waist=headPitch=actAge=0;
            lookingBack=false;
            lastAct=null;
            left.reset(-176,-41,-16);
            right.reset(198,-139,-18);
        }

        void restoreEnding(CurtainStory story) {
            lastAct=Act.FINALE;
            lastCue=story.changedAt;
            actStart=-CurtainCall.LESSON_AT;
            feet.reset(CurtainCall.KING_X,CurtainCall.KING_SCALE);
            update(story,0,1);
        }

        void update(CurtainStory story,float time,float ease) {
            Act act=story.act;
            Finger l=story.left,r=story.right;
            boolean explore=act==Act.EXPLORE;
            if (explore && (r==null || (atFalls(l) && !atFalls(r)))) {
                Finger swap=l;
                l=r;
                r=swap;
            }
            boolean contact=explore && atFalls(r);
            if (lastAct!=act || lastCue!=story.changedAt) {
                actStart=time;
                lastCue=story.changedAt;
            }
            actAge=time-actStart;
            float destination=switch(act) {
                case EXPLORE -> contact ? 879 : r==null ? bodyX : 735+144*unit((r.x()-.18f)/.41f);
                case PART -> 1260;
                case BECKON -> 1110;
                case FINALE -> actAge<CurtainCall.DEPART ? bodyX : CurtainCall.KING_X;
            };
            if (lastAct==null) feet.reset(act==Act.FINALE ? 1110 : destination);
            else feet.move(destination,act,time);
            lastAct=act;
            bodyX=feet.x;
            if (act==Act.FINALE) {
                finishCall(story.callingSide,ease);
            } else {
                left.steer(-1,l,act,story.waving(-1),time,ease);
                if (contact) {
                    right.lastSeen=time;
                    right.move((LIGHT_PX-destination)/SCALE,SOLE+(LIGHT_PY-680)/SCALE,0,true,ease);
                } else right.steer(1,r,act,story.waving(1),time,ease);
            }
            // Raise the leading shoulder and let the pelvis settle into a pull.
            float pull=act==Act.PART && story.joined ? story.opening : 0;
            float tilt=explore ? 0 : Math.max(-8,Math.min(8,(right.y-left.y)*.029f));
            float head=0, crouch=0;
            lookingBack=false;
            switch (act) {
                case EXPLORE -> {
                    // Look down at the light without disturbing the point of contact.
                    float study=beat(actAge,0,.52f,1.35f);
                    if (r!=null) {
                        float near=unit(1-Math.abs(r.x()-LIGHT_X)/.32f);
                        study=Math.max(study,near);
                    }
                    head=contact ? 8-14*story.progress : 12*study;
                }
                case PART -> {
                    float brace=story.joined ? 1-pull : 0;
                    crouch=brace*9;
                    head=brace*11-9*pull;
                }
                case BECKON -> {
                    float peer=story.lowered ? 0 : beat(actAge,.14f,.68f,1.36f);
                    tilt+=9*peer;
                    head=-16*peer;
                    crouch=5*peer;
                }
                case FINALE -> {
                    // The head turns on a short dip, like turning the leather at the neck pin.
                    float turn=beat(actAge,0,.16f,.34f)+beat(actAge,.73f,.90f,1.08f);
                    lookingBack=actAge>=.16f && actAge<.90f;
                    float nod=beat(actAge,CurtainCall.SALUTE+.28f,CurtainCall.SALUTE+.74f,
                            CurtainCall.SALUTE+1.28f);
                    float welcome=beat(actAge,3.16f,3.86f,4.78f);
                    head=turn*16+nod*18-(lookingBack ? 7 : 0);
                    tilt+=nod*6-(lookingBack ? 7 : 0)-welcome*4;
                    crouch=turn*8+nod*7;
                }
            }
            float slow=1-(float)Math.pow(1-ease,.58f);
            headPitch+=(head-headPitch)*ease;
            lean+=(tilt+feet.weight*3-lean)*slow;
            waist+=(-lean*.45f+feet.weight*6-waist)*slow;
            bend+=(crouch+pull*13+Math.abs(feet.weight)*5-bend)*slow;
            drop=Math.max(bend,Math.max(feet.minDrop(-1),feet.minDrop(1)));
        }

        private void finishCall(int side,float ease) {
            // Follow through with the player's raised hand, then invite the troop from the left.
            float t=actAge;
            float cue=1-CurtainCall.ease((t-.60f)/.38f);
            float curl=beat(t,.14f,.31f,.49f)+beat(t,.49f,.67f,.86f);
            float step=beat(t,.96f,1.91f,3.25f);
            float crown=beat(t,3.22f,3.92f,4.85f);
            float blend=ease*CurtainCall.ease(t/.14f);
            float l=side<0 ? cue : 0, r=side>0 ? cue : 0;
            left.move(-188+60*l*curl+34*step,-141-98*l-51*curl+75*step-65*crown,
                    -12-30*curl,false,blend);
            right.move(196-67*r*curl-24*step,-175-88*r+38*step-67*crown,
                    -15-32*curl*r,false,blend);
        }

        float hipY() { return Footwork.floor(bodyX)+(drop-SOLE)*feet.scale; }

        void plant(Leg leg) {
            boolean l=leg.side<0;
            float x=l ? feet.leftX : feet.rightX;
            float y=l ? feet.leftFloor-feet.leftLift : feet.rightFloor-feet.rightLift;
            leg.reach((x-bodyX)/feet.scale,(y-hipY())/feet.scale-18,73,65,-1);
        }
    }
}
