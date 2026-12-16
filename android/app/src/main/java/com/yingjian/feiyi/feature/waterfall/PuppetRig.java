package com.yingjian.feiyi.feature.waterfall;

import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;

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
            float wristX=x+side*Math.max(8,outward-HAND*(float)Math.cos(handAngle));
            reach(wristX,tipY-HAND*(float)Math.sin(handAngle),78,76,side);
            // The finger can turn relative to the rod, without folding back over its sleeve.
            float forearm=(float)Math.atan2(endY-midY,side*(endX-midX));
            handAngle=Math.max(forearm-.85f,Math.min(forearm+.85f,handAngle));
        }
    }

    static final class Leg extends Chain {
        Leg(int side) { super(side,20*side,0); }

        void step(float stride) {
            float lift=Math.max(0,side*stride);
            // Both boots face right. A forward knee and a separate ankle keep the sole flat.
            float ankleX=side<0 ? -60-17*stride : 49+28*stride;
            reach(ankleX,SOLE-18-23*lift,73,65,-1);
        }
    }

    static final class Target {
        float x,y,turn;
        boolean point;

        void move(float tx,float ty,float degrees,boolean pointing,float ease) {
            x+=(tx-x)*ease;
            y+=(ty-y)*ease;
            turn+=(degrees-turn)*ease;
            point=pointing;
        }
    }

    static final class Controls {
        final Target left=new Target(), right=new Target();
        float bodyX, walk;

        Controls() { reset(); }

        void reset() {
            bodyX=655;
            walk=0;
            left.move(-176,-41,-16,false,1);
            right.move(198,-139,-18,false,1);
        }

        void update(Act act,Finger a,Finger b,float time,float ease) {
            Finger l=null,r=null;
            boolean explore=act==Act.EXPLORE;
            if (a!=null && b!=null) {
                l=a.x()<b.x()?a:b;
                r=l==a?b:a;
                // Either index can start the scene. The forward hand must touch the light.
                if (explore && atFalls(l) && !atFalls(r)) {
                    Finger swap=l;
                    l=r;
                    r=swap;
                }
            } else if (a!=null) {
                if (explore || a.x()>=.5f) r=a;
                else l=a;
            }

            boolean contact=explore && atFalls(r);
            float destination=switch(act) {
                case EXPLORE -> contact ? 879 : r==null ? bodyX : 490+389*unit((r.x()-.18f)/.41f);
                case PART -> 1260;
                case BECKON, FINALE -> 1110;
            };
            walk=unit(Math.abs(destination-bodyX)/90);
            bodyX+=(destination-bodyX)*ease;
            if(act==Act.FINALE) {
                left.move(-204,-137,-12,false,ease);
                right.move(204,-196,-15,false,ease);
                return;
            }
            steer(left,-1,l,act,time,ease);
            if(contact) {
                right.move((LIGHT_PX-destination)/SCALE,SOLE+(LIGHT_PY-680)/SCALE,0,true,ease);
            } else {
                steer(right,1,r,act,time,ease);
            }
        }

        private static void steer(Target target,int side,Finger input,Act act,float t,float ease) {
            if (input==null) {
                float breath=6*(float)Math.sin(t*2.4+side);
                if (act==Act.PART) target.move(side*148,-110+breath,-12,false,ease);
                else if(side<0) target.move(-176,-41+breath,-16,false,ease);
                else target.move(198,-139+breath,-18,false,ease);
                return;
            }
            float x=act==Act.EXPLORE && side>0
                    ? 128+112*unit((input.x()-.25f)/.38f)
                    : 112+129*unit(side*(input.x()-.5f)/.31f);
            float y=-318+390*unit((input.y()-.13f)/.70f);
            float turn=side*input.tilt()*22-12;
            if (act==Act.BECKON && input.y()<.36f) {
                x=Math.min(145,x);
                turn+=23*(float)Math.sin(t*12);
            }
            target.move(side*x,y,turn,act==Act.EXPLORE && input.extended(),ease);
        }
    }
}
