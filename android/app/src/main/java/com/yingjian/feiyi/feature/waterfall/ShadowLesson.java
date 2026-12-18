package com.yingjian.feiyi.feature.waterfall;

import com.yingjian.feiyi.R;

/** Optional demonstrations. Their puppet has its own joints, independent of the final tableau. */
enum ShadowLesson {
    RODS(R.string.waterfall_rods_label, R.string.waterfall_rods_title,
            R.string.waterfall_rods_text, R.string.waterfall_next_joint),
    JOINTS(R.string.waterfall_joints_label, R.string.waterfall_joints_title,
            R.string.waterfall_joints_text, R.string.waterfall_next_light),
    LIGHT(R.string.waterfall_light_label, R.string.waterfall_light_title,
            R.string.waterfall_light_text, R.string.waterfall_return);

    final int label,title,body,action;

    ShadowLesson(int label,int title,int body,int action) {
        this.label=label;
        this.title=title;
        this.body=body;
        this.action=action;
    }

    ShadowLesson next() {
        return switch (this) {
            case RODS -> JOINTS;
            case JOINTS -> LIGHT;
            case LIGHT -> null;
        };
    }

    void pose(PuppetRig.Controls puppet,int side,float age) {
        float motion=.5f-.5f*(float)Math.cos(age*1.9);
        float reach=150, height=-92, wrist=-10;
        if (this==JOINTS) {
            reach=130+114*motion;
            height=-104-43*motion;
        } else if (this==LIGHT) {
            reach=202;
            height=-130-16*motion;
        }
        puppet.left.move(-reach,height,wrist,false,1);
        puppet.right.move(reach,height,wrist,false,1);
        if (this==RODS) {
            var hand=side<0 ? puppet.left : puppet.right;
            hand.move(side*(190-48*motion),-92-147*motion,-8-29*motion,false,1);
        }
        puppet.lookingBack=this==RODS && side<0;
        puppet.headPitch=4-8*motion;
    }
}
