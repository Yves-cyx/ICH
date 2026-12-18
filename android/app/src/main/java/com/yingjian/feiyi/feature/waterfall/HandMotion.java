package com.yingjian.feiyi.feature.waterfall;

import static com.yingjian.feiyi.feature.waterfall.CurtainStory.*;

/** Two screen-side tracks. Only live samples reach the story. */
final class HandMotion {
    final Track left=new Track(), right=new Track();

    static final class Track {
        Finger current;
        private Finger last;
        private long seen;

        private void update(Finger f,long now) {
            current=null;
            if (f==null) return;
            long dt=now-seen;
            if (last!=null && dt>0 && dt<=MAX_SAMPLE_MS) {
                float dx=f.x()-last.x(), dy=f.y()-last.y();
                // Damp idle noise. Fast reaches must still be able to cross the hold boundary.
                float slow=1-unit(((float)Math.hypot(dx,dy)-.005f)/.055f);
                float weight=1-(float)Math.exp(-dt/(12+60*slow*slow));
                float tilt=last.tilt()+(f.tilt()-last.tilt())*(1-(float)Math.exp(-dt/65f));
                f=new Finger(last.x()+weight*dx,last.y()+weight*dy,f.extended(),tilt);
            }
            current=last=f;
            seen=now;
        }

        float opacity(long now) {
            if (current!=null) return 1;
            return last==null ? 0 : .55f*unit(1-(now-seen)/350f);
        }

        private float distance(Finger f,long now) {
            if (last==null || now-seen>500) return Float.POSITIVE_INFINITY;
            return (float)Math.hypot(f.x()-last.x(),f.y()-last.y());
        }
    }

    // Return the side assigned to the first skeleton, independently of detector order.
    boolean sample(Finger a,Finger b,long now) {
        boolean firstLeft=false;
        if (a!=null && b!=null) firstLeft=a.x()<=b.x();
        else if (a!=null) {
            firstLeft=a.x()<.5f;
            if (Math.abs(a.x()-.5f)<.13f) {
                float l=left.distance(a,now), r=right.distance(a,now);
                if (Math.min(l,r)<.32f && Math.abs(l-r)>.025f) firstLeft=l<r;
            }
        }
        left.update(firstLeft ? a : b,now);
        right.update(firstLeft ? b : a,now);
        return firstLeft;
    }

    void clear() {
        left.current=left.last=right.current=right.last=null;
    }
}
