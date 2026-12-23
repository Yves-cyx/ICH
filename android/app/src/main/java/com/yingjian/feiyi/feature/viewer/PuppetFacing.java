package com.yingjian.feiyi.feature.viewer;

/** Match the material notes to the visible face of the flat puppet, in either direction. */
final class PuppetFacing {
    private PuppetFacing() {}

    static int at(double yaw, int previous) {
        // Cosine is the dot product with the normal. Allow a few degrees of latitude at 60° / 120°.
        double normal = Math.cos(yaw);
        if (normal > (previous == 0 ? .44 : .56)) return 0;
        if (normal < (previous == 2 ? -.44 : -.56)) return 2;
        return 1;
    }
}
