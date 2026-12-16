package com.yingjian.feiyi.feature.waterfall;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import com.yingjian.feiyi.R;
import java.io.IOException;
import java.io.InputStream;

import static com.yingjian.feiyi.feature.waterfall.CurtainStory.Act;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.Finger;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.unit;
import static com.yingjian.feiyi.feature.waterfall.PuppetRig.*;

@android.annotation.SuppressLint("ViewConstructor") // Added directly with a shared story.
final class WaterfallStage extends View {
    private static final RectF SCENE = new RectF(0,0,1860,846);
    private final CurtainStory story;
    private final Runnable update;
    private final Bitmap mountain;
    private final MonkeyPuppet monkey;
    private final Controls controls=new Controls();
    private final Shader lamp=new RadialGradient(0,-84,304,
            new int[]{0x89ffca62,0x30ffd284,0x00ffd284},
            new float[]{0,.55f,1},Shader.TileMode.CLAMP);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path water = new Path();
    private final Paint verse = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] assembly = {1086,1175,1364,1452};
    private final Shader shades = new LinearGradient(0,0,0,846,
            new int[]{0x99110d12,0,0,0xd4121017,0xfa120f16},
            new float[]{0,.21f,.74f,.91f,1},Shader.TileMode.CLAMP);
    private final Shader stream = new LinearGradient(0,0,0,655,
            new int[]{0xd725565b,0xff548889,0xf69dcac2,0xf1fcf5cd},null,Shader.TileMode.CLAMP);
    private final HandPanel handPanel = new HandPanel();
    private int insetLeft, insetBottom;
    private Finger a,b;
    private boolean camera,touched;
    private long trackingExpiresAt, previousFrame;
    private float opening;
    private final long start=SystemClock.uptimeMillis();

    WaterfallStage(Context context,CurtainStory story,Runnable update) {
        super(context);
        monkey=new MonkeyPuppet(context.getAssets());
        this.story=story;
        this.update=update;
        try (InputStream in=context.getAssets().open("waterfall/mountain.png")) {
            mountain=BitmapFactory.decodeStream(in);
        } catch(IOException e) { throw new IllegalStateException(e); }
        verse.setTypeface(Typeface.create(Typeface.SERIF,Typeface.BOLD));
        verse.setTextAlign(Paint.Align.CENTER);
        setClickable(true);
        setContentDescription(context.getString(R.string.waterfall_entry));
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    void reset() {
        touched=false;
        release();
        opening=0;
        controls.reset();
    }

    void setPanelInsets(int left, int bottom) {
        insetLeft=left;
        insetBottom=bottom;
    }

    void camera(boolean active) {
        camera=active;
        touched=false;
        release();
    }

    boolean touched() { return touched; }

    private void release() {
        handPanel.setHands(null,null);
        a=b=null;
        story.interrupt();
    }

    void observe(TrackedHand first,TrackedHand second,long time) {
        if (!camera) return;
        handPanel.setHands(first,second);
        a=first==null ? null : first.finger;
        b=second==null ? null : second.finger;
        // Empty detections clear immediately. Allow for slow inference between valid
        // results, but never count the display grace period as a held gesture.
        long now=SystemClock.uptimeMillis();
        trackingExpiresAt=now+Math.max(460,Math.min(1800,2*(now-time)));
        story.accept(a,b,time);
        update.run();
    }

    int hint() {
        if (camera && a==null) return R.string.waterfall_missing;
        return switch(story.act) {
            case EXPLORE -> R.string.waterfall_explore;
            case PART -> story.joined ?
                    (camera?R.string.waterfall_split:R.string.waterfall_split_touch) :
                    (camera?R.string.waterfall_join:R.string.waterfall_join_touch);
            case BECKON -> story.lowered ?
                    (camera?R.string.waterfall_raise:R.string.waterfall_raise_touch) :
                    (camera?R.string.waterfall_lower:R.string.waterfall_lower_touch);
            case FINALE -> R.string.waterfall_finish;
        };
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (camera || story.act==Act.FINALE) return false;
        int type=event.getActionMasked();
        if (type==MotionEvent.ACTION_UP || type==MotionEvent.ACTION_CANCEL) {
            release();
            if (type==MotionEvent.ACTION_UP) performClick();
            return true;
        }
        touched=true;
        a=b=null;
        for(int i=0;i<event.getPointerCount();i++) {
            if (type==MotionEvent.ACTION_POINTER_UP && i==event.getActionIndex()) continue;
            Finger f=new Finger(unit(event.getX(i)/getWidth()),unit(event.getY(i)/getHeight()),true);
            if(a==null) a=f;
            else { b=f; break; }
        }
        update.run();
        return true;
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    @Override protected void onDraw(Canvas c) {
        long now=SystemClock.uptimeMillis();
        if (!camera && a!=null) {
            story.accept(a,b,now);
            update.run();
        } else if(camera && a!=null && now>trackingExpiresAt) {
            release();
            update.run();
        }
        float t=(now-start)*.001f;
        float ease=1-(float)Math.exp(-Math.min(120,now-previousFrame)/82f);
        previousFrame=now;
        opening+=(story.opening-opening)*ease;
        c.save();
        c.scale(getWidth()/1860f,getHeight()/846f);
        p.setColor(0xffffffff);
        p.setStyle(Paint.Style.FILL);
        c.drawBitmap(mountain,null,SCENE,p);
        drawWater(c,t);
        if(story.act==Act.EXPLORE) drawLight(c,t);
        drawActors(c,t,ease,(now-story.changedAt)*.001f);
        if(story.act!=Act.FINALE) {
            spotlight(c,a);
            spotlight(c,b);
        }
        p.setAlpha(255);
        p.setShader(shades);
        c.drawRect(SCENE,p);
        p.setShader(null);
        if (story.act!=Act.FINALE) {
            for(int i=0;i<3;i++) {
                p.setColor(i<=story.act.ordinal()?0xffffd88e:0x88ffedc3);
                float x=930+(i-1)*38;
                c.drawCircle(x,729,i==story.act.ordinal()?7:4,p);
            }
            if (story.progress>0) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(3);
                float x=930+(story.act.ordinal()-1)*38;
                c.drawArc(x-12,717,x+12,741,-90,360*story.progress,false,p);
            }
        }
        c.restore();
        if (camera && story.act!=Act.FINALE) {
            handPanel.draw(c,getWidth(),getHeight(),insetLeft,insetBottom);
        }
        if(isShown()) postInvalidateOnAnimation();
    }

    private void drawWater(Canvas c,float t) {
        // Two sheets diverge from the lip. Flow lines stay inside each sheet.
        for(int sign=-1;sign<=1;sign+=2) {
            c.save();
            c.translate(1260,0);
            c.scale(sign,1);
            float gap=opening*205;
            water.rewind();
            water.moveTo(-2,0);
            water.cubicTo(-2,135,gap-5,135,gap-2,330);
            water.quadTo(gap-2,470,gap-2+18*opening,650);
            water.lineTo(242+gap*.26f,650);
            water.cubicTo(238+gap*.26f,474,188+gap*.4f,212,216,0);
            water.close();
            c.clipPath(water);
            p.setAlpha(255);
            p.setShader(stream);
            p.setStyle(Paint.Style.FILL);
            c.drawRect(-3,0,344,655,p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            for(int i=0;i<82;i++) {
                float x=i*4.1f;
                float shift=3*(float)Math.sin(t*1.8+i);
                p.setColor(i%4==0 ? 0x35ffe8b7 : 0x2071a7aa);
                p.setStrokeWidth(i%4==0?1.8f:6f);
                water.rewind();
                water.moveTo(x,0);
                water.cubicTo(x-19,183,x+shift,419,x+14+shift,662);
                c.drawPath(water,p);
            }
            for(int i=0;i<78;i++) {
                float x=(i*83)%324;
                float y=(i*197+t*(350+(i%7)*55))%875-211;
                p.setColor(i%3==0?0x86fffed6:0x5065a6a7);
                p.setStrokeWidth(1+i%3);
                c.drawLine(x,y,x+3,y+53+(i%8)*23,p);
            }
            c.restore();
            p.setStyle(Paint.Style.FILL);
            for(int i=0;i<48;i++) {
                float f=(t*.94f+i*.38f)%1;
                float x=1260+sign*(gap+(238-gap*.74f)*(i%19)/18f);
                float y=648-58*f*(1-f)*(i%5);
                p.setColor(i%3==0?0x8affedc1:0x609be0d7);
                float px=x+sign*22*f;
                float r=5+(1-f)*18;
                c.drawOval(px-r*1.5f,y-r*.58f,px+r*1.5f,y+r*.58f,p);
                p.setColor(0xcbfff3d4);
                c.drawCircle(px,648-84*f*(1-f)*(i%5),1+(1-f)*4,p);
            }
        }
    }

    private void drawActors(Canvas c,float t,float ease,float age) {
        boolean finale=story.act==Act.FINALE;
        controls.update(story.act,a,b,t,ease);
        float bodyX=controls.bodyX, walk=controls.walk;
        float base=680-27*smooth(unit((bodyX-879)/220));
        float scale=SCALE;
        if (finale) {
            float f=smooth(unit((age-.45f)/2.3f));
            bodyX+=(1271-bodyX)*f;
            scale=SCALE-.44f*f;
            base=653-10*f;
            walk=unit(f*9)*unit((1-f)*9);
            for(int i=0;i<assembly.length;i++) {
                float elapsed=age-.4f*i;
                if(elapsed<=0) continue;
                float step=unit(elapsed/3.2f);
                float x=-65+step*(assembly[assembly.length-1-i]+65);
                float s=.41f-(.15f+i%2*.045f)*step;
                float moving=unit((1-step)*8);
                float bounce=Math.abs((float)Math.sin(t*9+i))*25*moving;
                float bow=smooth(unit((elapsed-3.2f)*2.3f));
                c.save();
                c.translate(x,684-34*step-SOLE*s-bounce);
                c.scale(i<2 && step>.97f?-s:s,s);
                c.rotate(bow*23,0,110);
                monkey.follower(c,t+i,(float)Math.sin(t*11+i)*moving,bow);
                c.restore();
            }
            drawVerse(c,smooth(unit((age-3.6f)/1.15f)));
        }
        float stride=(float)Math.sin(t*11)*walk;
        c.save();
        c.translate(bodyX,base-SOLE*scale);
        c.scale(scale,scale);
        p.setStyle(Paint.Style.FILL);
        p.setAlpha(255);
        p.setShader(lamp);
        c.drawRect(-305,-389,305,221,p);
        p.setShader(null);
        p.setColor(0x66321912);
        c.drawOval(-90,SOLE-5,92,SOLE+6,p);
        monkey.draw(c,t,controls,stride);
        c.restore();
    }

    private void drawVerse(Canvas c,float reveal) {
        if (reveal<=0) return;
        c.save();
        c.translate(610,211+(1-reveal)*40);
        verse.setTextSize(61);
        verse.setColor(0xff4a241d);
        verse.setAlpha((int)(250*reveal));
        String couplet="花果山福地水帘洞洞天";
        for(int i=0;i<10;i++) {
            c.drawText(couplet,i,i+1,i<5?54:-39,54+(i%5)*70,verse);
        }
        verse.setColor(0xffa32c17);
        verse.setAlpha((int)(220*reveal));
        c.drawRoundRect(-128,235,-86,332,6,6,verse);
        verse.setColor(0xffffdc95);
        verse.setAlpha((int)(255*reveal));
        verse.setTextSize(23);
        c.drawText("美",-107,263,verse);
        c.drawText("猴",-107,291,verse);
        c.drawText("王",-107,319,verse);
        c.restore();
    }

    private static float smooth(float x) { return x*x*(3-2*x); }

    private void drawLight(Canvas c,float t) {
        float pulse=(float)Math.sin(t*3);
        p.setColor(0x55fff2a0);
        c.drawCircle(LIGHT_PX,LIGHT_PY,48+pulse*6+story.progress*30,p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4);
        p.setColor(0xffffefac);
        c.drawCircle(LIGHT_PX,LIGHT_PY,32+pulse*4,p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xffffbe39);
        c.drawCircle(LIGHT_PX,LIGHT_PY,13,p);
    }

    private void spotlight(Canvas c,Finger finger) {
        if(finger==null || (story.act==Act.EXPLORE && CurtainStory.atFalls(finger))) return;
        float x=finger.x()*1860,y=finger.y()*846;
        p.setColor(0x80182e2c);
        c.drawCircle(x,y,17,p);
        p.setColor(finger.extended()?0xffffd466:0xfff9f2d0);
        c.drawCircle(x,y,10,p);
    }
}
