package com.yingjian.feiyi.feature.craft;

import static org.junit.Assert.*;
import org.junit.Test;

public class DyeResistTest {
    @Test public void edgeKnotsLeaveOppositeCornerUntouched() {
        DyeResist field=new DyeResist(72);
        field.add(.075f,.075f,.15f,1);
        assertEquals(1f,field.sample(143,143),0f);
        assertTrue(field.sample(11,11)<.05f);
    }

    @Test public void tighterKnotLeavesLessInk() {
        DyeResist loose=new DyeResist(72), tight=new DyeResist(72);
        loose.add(.5f,.5f,.1f,0);
        tight.add(.5f,.5f,.1f,2);
        assertTrue(loose.sample(72,72)>tight.sample(72,72));
    }

    @Test public void overlappingPatternsAreIndependentOfOrder() {
        DyeResist a=new DyeResist(72), b=new DyeResist(72);
        a.add(.36f,.5f,.16f,1);
        a.add(.55f,.47f,.16f,0);
        b.add(.55f,.47f,.16f,0);
        b.add(.36f,.5f,.16f,1);
        for(int y=0;y<144;y++) for(int x=0;x<144;x++) {
            float v=a.sample(x,y);
            assertTrue(v>=0 && v<=1);
            assertEquals(v,b.sample(x,y),0);
        }
    }
}
