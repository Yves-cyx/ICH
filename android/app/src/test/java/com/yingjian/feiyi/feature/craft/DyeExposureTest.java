package com.yingjian.feiyi.feature.craft;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class DyeExposureTest {
    @Test public void shallowSoakOnlyDarkensTheLowerPart() {
        DyeExposure dye = new DyeExposure();
        float untouched = dye.strength(.1f);
        dye.soak(.5f, 1f);
        assertEquals(untouched, dye.strength(.1f), .001f);
        assertTrue(dye.strength(.8f) > untouched);
        float partial = dye.strength(.8f);
        dye.soak(0, 2f);
        assertEquals(partial, dye.strength(.8f), .001f);
        dye.soak(.5f, 1f);
        assertTrue(dye.strength(.8f) > partial);
    }

    @Test public void strengthIsBoundedAndIndependentOfFrameRate() {
        DyeExposure quick = new DyeExposure();
        DyeExposure slow = new DyeExposure();
        for (int i=0; i<120; i++) quick.soak(1,1f/60);
        for (int i=0; i<40; i++) slow.soak(1,1f/20);
        assertEquals(quick.strength(.4f), slow.strength(.4f), .001f);
        slow.soak(1,10);
        assertEquals(1, slow.strength(0), .001f);
        assertEquals(1, slow.strength(1), .001f);
    }

    @Test public void snapshotSurvivesReset() {
        DyeExposure dye = new DyeExposure();
        dye.soak(.75f, 2f);
        float value = dye.strength(.64f);
        float[] saved = dye.snapshot();
        dye.restore(null);
        assertTrue(dye.strength(.64f) < value);
        dye.restore(saved);
        assertEquals(value, dye.strength(.64f), .001f);
    }
}
