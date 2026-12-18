package com.yingjian.feiyi.feature.waterfall;

import static com.yingjian.feiyi.feature.waterfall.CurtainStory.unit;

/** Choreography in seconds from the successful beckon. No timers survive a replay. */
final class CurtainCall {
    static final float DEPART=.92f;
    static final float SALUTE=5.20f;
    static final float COUPLET=5.42f;
    static final float SEAL=6.64f;
    static final float LESSON_AT=SEAL+.66f;
    static final float KING_X=1271, KING_SCALE=.71f;
    private static final float TAKEOFF=.32f;

    static float ease(float value) {
        float u=unit(value);
        return u*u*(3-2*u);
    }

    static float beat(float time,float start,float peak,float end) {
        if (time<start || time>=end) return 0;
        return time<peak ? ease((time-start)/(peak-start)) : ease((end-time)/(end-peak));
    }

    enum Role {
        // Exit marks frame the king. The first two cross behind him before turning in.
        SCOUT(.42f,3.62f,1496,.30f,9),
        LEAPER(.99f,4.08f,1389,.255f,7),
        LOOKOUT(1.52f,4.77f,1150,.31f,7),
        STRAGGLER(2.58f,5.15f,1034,.265f,8);

        final float enter,arrive,mark,size;
        final int steps;

        float jumpStart() { return enter+(arrive-enter)*TAKEOFF; }

        Role(float enter,float arrive,float mark,float size,int steps) {
            this.enter=enter;
            this.arrive=arrive;
            this.mark=mark;
            this.size=size;
            this.steps=steps;
        }
    }

    /** Reused for each follower. Feet, hands and head are posed independently of the lead. */
    static final class Follower {
        float x,floor,size,lift,stride,bend,lean,head,tail;
        float frontX,frontY,frontTurn,backX,backY;
        boolean faceLeft,glance;

        boolean pose(Role role,float age) {
            if (age<role.enter) return false;
            float t=age-role.enter;
            float duration=role.arrive-role.enter;
            float p=unit(t/duration);
            float peek=0, pace=1;
            if (role==Role.LOOKOUT) {
                // Stop just inside the wings, peer around the rock, then catch up.
                peek=beat(t,.50f,.78f,1.08f);
                pace=1-ease((t-.40f)/.16f)+ease((t-1.03f)/.14f);
                p=t<.56f ? .19f*ease(t/.56f)
                        : .19f+.81f*unit((t-1.03f)/(duration-1.03f));
            }
            // Constant approach, then brake into the final mark.
            float travel=p<.8f ? p/.9f : 1-(1-p)*(1-p)/.36f;
            x=-100+(role.mark+100)*travel;
            size=role.size+.135f*(1-travel);
            floor=681-28*travel;
            float run=(1-ease((p-.80f)/.2f))*pace;
            float phase=travel*role.steps;
            float f=phase-(int)phase;
            float skip=4*f*(1-f)*run;
            stride=(float)Math.sin(phase*Math.PI)*run;
            lift=skip*16;
            float bow=ease((age-SALUTE-.155f*role.ordinal())/.42f);
            float land=beat(age,role.arrive-.14f,role.arrive,role.arrive+.22f);
            bend=land*15+bow*23;
            lean=run*12+bow*30;
            head=-run*6+bow*10;
            tail=-12*stride+bow*18;
            faceLeft=role.mark>1271 && age>=role.arrive;
            glance=false;
            frontX=148;
            frontY=-137+stride*62;
            frontTurn=-10;
            backX=-159;
            backY=-83-stride*53;

            switch (role) {
                case SCOUT -> {
                    float check=beat(age,role.arrive-.36f,role.arrive,role.arrive+.47f);
                    glance=check>.4f && !faceLeft;
                    head-=12*check;
                    frontY-=90*check;
                    backY-=114*check;
                }
                case LEAPER -> {
                    // One longer ballistic arc, with a crouch on each side of it.
                    float air=unit((p-TAKEOFF)/.29f);
                    float jump=4*air*(1-air);
                    float crouch=beat(p,.23f,.30f,.34f)+beat(p,.59f,.64f,.71f);
                    lift=lift*(1-jump)+jump*112;
                    stride+=(1-stride)*jump;
                    bend+=crouch*23;
                    head-=15*jump;
                    lean+=crouch*10-jump*14;
                    frontY-=146*jump;
                    backY-=106*jump;
                    tail-=28*jump;
                }
                case LOOKOUT -> {
                    bend+=16*peek;
                    lean+=22*peek;
                    head-=30*peek;
                    frontX-=45*peek;
                    frontY-=142*peek;
                    backY+=51*peek;
                }
                case STRAGGLER -> {
                    float wave=ease(t/.26f)*(1-ease((p-.69f)/.26f));
                    float swing=(float)Math.sin(t*12);
                    frontX+=wave*(-19+31*swing);
                    frontY+=wave*(-277-frontY);
                    frontTurn+=wave*36*swing;
                    head-=14*wave;
                    tail+=12*wave*swing;
                }
            }
            // Fold the front arm into a salute. Only the waist bows, so the boots stay grounded.
            frontX+=(107-frontX)*bow;
            frontY+=(-100-frontY)*bow;
            frontTurn-=38*bow;
            backX+=57*bow;
            backY+=89*bow;
            return true;
        }
    }
}
