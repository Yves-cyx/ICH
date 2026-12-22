package com.yingjian.feiyi.feature.viewer;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class PuppetFacingTest {
    private static int facing(int degrees, int previous) {
        return PuppetFacing.at(Math.toRadians(degrees), previous);
    }

    @Test public void handlesBothTurnDirectionsAndArbitraryTurns() {
        for (int base : new int[] {-720, -360, 0, 360, 720}) {
            assertEquals(0, facing(base - 8, 1));
            assertEquals(1, facing(base + 82, 0));
            assertEquals(2, facing(base + 172, 1));
            assertEquals(1, facing(base + 262, 2));
            assertEquals(0, facing(base + 352, 1));
        }
    }

    @Test public void aSmallWobbleNearTheBoundaryDoesNotFlipTheCaption() {
        assertEquals(0, facing(61, 0));
        assertEquals(1, facing(66, 0));
        assertEquals(1, facing(58, 1));
        assertEquals(0, facing(54, 1));
        assertEquals(1, facing(122, 1));
        assertEquals(2, facing(126, 1));
        assertEquals(2, facing(119, 2));
        assertEquals(1, facing(114, 2));
    }
}
