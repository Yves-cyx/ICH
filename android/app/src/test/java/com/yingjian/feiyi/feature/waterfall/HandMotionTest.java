package com.yingjian.feiyi.feature.waterfall;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;

public final class HandMotionTest {
    private final HandMotion motion=new HandMotion();
    private final Finger left=new Finger(.28f,.59f,true);
    private final Finger right=new Finger(.7f,.34f,true);

    @Test public void singleHandNearCentreKeepsItsSlotButMissingHandCannotScore() {
        motion.sample(right,left,1000);
        motion.sample(new Finger(.47f,.33f,true),null,1050);
        assertNotNull(motion.right.current);
        assertNull(motion.left.current);
        assertTrue(motion.left.opacity(1100)>0);
        assertEquals(0,motion.left.opacity(1580),0);
        motion.clear();
        assertEquals(0,motion.right.opacity(1101),0);
    }

    @Test public void jitterIsDampedButLargeMovementsAndReappearanceAreResponsive() {
        motion.sample(left,right,0);
        motion.sample(left,new Finger(.706f,.346f,true),33);
        assertTrue(motion.right.current.y()>.34f && motion.right.current.y()<.344f);
        motion.sample(left,new Finger(.7f,.76f,true),66);
        assertTrue(motion.right.current.y()>.66f);
        motion.sample(left,null,100);
        motion.sample(left,right,800);
        assertEquals(.34f,motion.right.current.y(),.001);
    }

    @Test public void phoneTracePassesThroughTheActualFilterAndHoldTogether() {
        var story=new CurtainStory();
        story.restore(Act.BECKON,0);
        int[] ms={0,200,300,340,420,540,700,740,900,1020};
        int[] y={350,350,247,201,203,207,215,219,216,216};
        for(int i=0;i<ms.length;i++){
            motion.sample(left,new Finger(.63f,y[i]/582f,true),ms[i]);
            story.acceptSides(motion.left.current,motion.right.current,ms[i]);
        }
        assertEquals(Act.FINALE,story.act);
    }
}
