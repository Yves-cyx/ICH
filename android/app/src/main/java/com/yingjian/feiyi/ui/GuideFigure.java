package com.yingjian.feiyi.ui;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import androidx.appcompat.widget.AppCompatImageView;

/** The two moving pieces turn around the neck and brass shoulder rivet of journey_guide. */
public final class GuideFigure extends AppCompatImageView {
    private final Path head = androidx.core.graphics.PathParser.createPathFromPathData(
            "M0 0H1254V424H866L794 518L690 562H589L0 534Z");
    private final Path arm = androidx.core.graphics.PathParser.createPathFromPathData(
            "M902 441L758 613L754 670L785 838L1254 916V441Z");
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long greet;
    private boolean speaking, thinking;

    public GuideFigure(Context context, AttributeSet attrs) { super(context,attrs); }
    void mood(boolean thinking, boolean speaking) {
        this.thinking = thinking;
        this.speaking = speaking;
        invalidate();
    }
    void wave() { greet = android.os.SystemClock.uptimeMillis(); invalidate(); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); wave(); }

    @Override protected void onDraw(Canvas c) {
        var figure = getDrawable();
        if (figure == null) return;
        boolean animate = android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled();
        long now = android.os.SystemClock.uptimeMillis();
        float elapsed = (now-greet)*.001f;
        float t = animate ? now%60000*.001f : 0;
        float nod = (float)Math.sin(t*(speaking ? 12 : 2.3));
        float wave = animate && elapsed<1.55f ? (float)(Math.sin(elapsed*12)*Math.sin(elapsed*2.02)) : 0;
        c.save();
        float s = Math.min(getWidth(),getHeight())/1320f;
        c.translate(getWidth()/2f-627*s,getHeight()/2f-(620+16*(float)Math.sin(t*2.1f))*s);
        c.scale(s,s);
        c.save();
        c.clipPath(head,Region.Op.DIFFERENCE);
        c.clipPath(arm,Region.Op.DIFFERENCE);
        piece(c);
        c.restore();
        c.save();
        c.rotate(wave*15 + nod*3,774,637);
        c.clipPath(arm);
        piece(c);
        c.restore();
        c.rotate((thinking ? -8 : 0)+nod*(speaking ? 4 : 2.4f),651,555);
        c.clipPath(head);
        piece(c);
        if (animate && now%3680<135) {
            eyelid(c,589,434,-5);
            eyelid(c,751,406,-21);
        }
        if (speaking && nod<-.1) {
            pen.setStyle(Paint.Style.FILL);
            pen.setColor(0xffffd399);
            c.drawOval(653,491,720,530,pen);
            pen.setColor(0xff872924);
            pen.setStrokeWidth(9);
            c.drawLine(653,487,717,479,pen);
        }
        c.restore();
        if (animate && isShown() && (elapsed<1.55f || speaking || thinking || getWidth()>getResources().getDisplayMetrics().density*70))
            postInvalidateDelayed(42);
    }
    private void piece(Canvas c) {
        var d = getDrawable();
        c.save();
        c.scale(1254f/d.getBounds().width(),1254f/d.getBounds().height());
        d.draw(c);
        c.restore();
    }
    private void eyelid(Canvas c,int x,int y,int angle) {
        c.save();
        c.translate(x,y);
        c.rotate(angle);
        pen.setStyle(Paint.Style.FILL);
        pen.setColor(0xffffdbad);
        c.drawOval(-58,-38,54,31,pen);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(10);
        pen.setColor(0xff502118);
        c.drawArc(-56,-25,50,13,10,158,false,pen);
        c.restore();
    }
}
