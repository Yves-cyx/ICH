package com.yingjian.feiyi.feature.waterfall;

import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;

/** Render-only lag, independently of the measured hand distance that advances the story. */
final class CurtainFlow {
    float opening, spray, burst;
    float focus=330;
    private Act previous=Act.EXPLORE;

    void advance(CurtainStory story,float dt) {
        if (story.act==Act.EXPLORE) {
            opening=spray=burst=0;
            focus=330;
        } else {
            float before=opening;
            float k=1-(float)Math.exp(-dt/.073f);
            opening+=(story.opening-opening)*k;
            float speed=(opening-before)/Math.max(.005f,dt);
            spray=Math.max(spray*(float)Math.exp(-dt/.18f),unit(speed*.32f));
            float target=story.act==Act.PART ? 160+340*unit((story.pullHeight-.16f)/.68f) : 330;
            focus+=(target-focus)*k;
            if (story.act==Act.BECKON && previous==Act.PART) burst=1;
            else burst=Math.max(0,burst-dt/.62f);
        }
        previous=story.act;
    }
}
