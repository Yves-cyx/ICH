package com.yingjian.feiyi.feature.craft;

import androidx.annotation.StringRes;

import com.yingjian.feiyi.R;

enum PaperCutPattern {
    FLOWER(R.string.paper_pattern_flower),
    BUTTERFLY(R.string.paper_pattern_butterfly),
    WINDOW(R.string.paper_pattern_window),
    LOTUS(R.string.paper_pattern_lotus);

    @StringRes final int title;

    PaperCutPattern(@StringRes int title) {
        this.title = title;
    }

    void cutSample(PaperCutDocument paper) {
        switch (this) {
            case LOTUS -> lotus(paper);
            case FLOWER -> PaperCutLesson.drawSample(paper);
            case BUTTERFLY -> {
                paper.cut(leaf(.12f, .24f, .76f, .58f, .55f, .17f, .55f, .70f), null);
                paper.cut(leaf(.11f, .50f, .49f, .77f, .42f, .53f, .21f, .84f), null);
                paper.cut(leaf(.46f, .10f, .72f, .22f, .73f, .08f, .56f, .27f), null);
                paper.cut(new float[] { 1f, .27f, .89f, .57f, .77f, .72f, .65f, .92f, .35f, 1f, 1f, 1f }, null);
            }
            case WINDOW -> {
                paper.cut(new float[] { .28f, .08f, .47f, .26f, .28f, .45f, .09f, .26f }, null);
                paper.cut(new float[] { .63f, .36f, .81f, .54f, .63f, .72f, .45f, .54f }, null);
                paper.cut(new float[] { .26f, .56f, .39f, .72f, .26f, .88f, .13f, .72f }, null);
                paper.cut(new float[] { 1f, .69f, .69f, 1f, 1f, 1f }, null);
            }
        }
    }

    // A folded quarter contains two full petals and two half petals on the creases.
    private static void lotus(PaperCutDocument paper) {
        int steps = 64;
        float[] outside = new float[2*(steps+2)];
        for (int i=0;i<=steps;i++) {
            double a = Math.PI*.5*i/steps;
            double r = .91+.09*Math.cos(a*8);
            outside[2*i] = (float)(r*Math.cos(a));
            outside[2*i+1] = (float)(r*Math.sin(a));
        }
        outside[outside.length-2] = outside[outside.length-1] = 1;
        paper.cut(outside,null);
        paper.cut(new float[]{0,0,.115f,0,.07f,.07f,0,.115f},null);
        for(int i=0;i<=4;i++) {
            double a = i*Math.PI/8;
            float end = i%2==0 ? .74f : .72f;
            petal(paper,a,.17f,end,.154f);
            if(i%2==0) petal(paper,a,.78f,.94f,.128f);
            if(i<4) petal(paper,a+Math.PI/16,.43f,.79f,.109f);
        }
    }

    private static void petal(PaperCutDocument paper,double angle,float start,float end,float width) {
        float[] points = leaf(start,0,end,0,end-.085f,width,end-.085f,-width);
        float c = (float)Math.cos(angle),s = (float)Math.sin(angle);
        for(int j=0;j<points.length;j+=2) {
            float x = points[j], y = points[j+1];
            points[j] = x*c-y*s;
            points[j+1] = x*s+y*c;
        }
        paper.cut(points,null);
    }

    private static float[] leaf(float ax, float ay, float bx, float by,
                                float cx, float cy, float dx, float dy) {
        int half = 20;
        float[] points = new float[half * 4];
        for (int i = 0; i < half; i++) {
            float t = i / (float) half;
            float mid = 2f * t * (1f - t);
            float start = (1f - t) * (1f - t);
            float end = t * t;
            points[i * 2] = start * ax + mid * cx + end * bx;
            points[i * 2 + 1] = start * ay + mid * cy + end * by;
            int other = (half + i) * 2;
            points[other] = start * bx + mid * dx + end * ax;
            points[other + 1] = start * by + mid * dy + end * ay;
        }
        return points;
    }
}
