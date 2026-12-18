package com.yingjian.feiyi.feature.waterfall;

import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;
import static com.yingjian.feiyi.feature.waterfall.PuppetRig.*;

/** One weight transfer at a time. Boots stay in stage coordinates while the pelvis moves. */
final class Footwork {
    float x,scale,leftX,rightX,leftLift,rightLift,leftFloor,rightFloor,weight;
    private float start,end,startScale,endScale,started,duration;
    private boolean moving;

    void reset(float centre) {
        reset(centre,SCALE);
    }

    void reset(float centre,float size) {
        moving=false;
        x=centre;
        scale=size;
        leftX=x-50*scale;
        rightX=x+45*scale;
        leftFloor=rightFloor=floor(x);
        weight=leftLift=rightLift=0;
    }

    static float floor(float x) { return 680-27*smooth((x-879)/220); }

    private static float smooth(float v) {
        float f=unit(v);
        return f*f*(3-2*f);
    }

    void move(float goal,Act act,float now) {
        if (!moving) {
            float distance=goal-x;
            if (Math.abs(distance)<(act==Act.EXPLORE && goal!=879 ? 10 : .1f)) return;
            start=x;
            startScale=scale;
            // Finish a planted step even if a new hint arrives in the middle of it.
            float limit=act==Act.FINALE ? 90 : 150;
            int count=(int)Math.ceil(Math.abs(distance)/limit);
            end=start+distance/count;
            endScale=act==Act.FINALE ? startScale+(CurtainCall.KING_SCALE-startScale)/count : SCALE;
            duration=switch(act) {
                case EXPLORE -> .30f;
                case PART -> .37f;
                case BECKON -> .66f;
                case FINALE -> 1.15f;
            };
            started=now;
            moving=true;
        }
        float p=unit((now-started)/duration);
        float body=smooth(p);
        x=start+(end-start)*body;
        scale=startScale+(endScale-startScale)*body;
        // Brief double support keeps the feet planted even on a coarse display clock.
        float first=smooth(p/.46f),second=smooth((p-.54f)/.46f);
        float l=end<start ? first : second, r=end<start ? second : first;
        float height=Math.min(24,Math.abs(end-start)*.25f);
        leftLift=height*4*l*(1-l);
        rightLift=height*4*r*(1-r);
        leftX=start-50*startScale+l*(end-start-50*(endScale-startScale));
        rightX=start+45*startScale+r*(end-start+45*(endScale-startScale));
        leftFloor=floor(start)+l*(floor(end)-floor(start));
        rightFloor=floor(start)+r*(floor(end)-floor(start));
        weight=(rightLift-leftLift)/24;
        if (p>=1) moving=false;
    }

    // Lower the hips enough for the leg to reach the planted ankle without stretching.
    float minDrop(int side) {
        float dx=((side<0 ? leftX : rightX)-x)/scale-20*side;
        float floorDelta=((side<0 ? leftFloor-leftLift : rightFloor-rightLift)-floor(x))/scale;
        return SOLE-18+floorDelta-(float)Math.sqrt(Math.max(0,137*137-dx*dx));
    }
}
