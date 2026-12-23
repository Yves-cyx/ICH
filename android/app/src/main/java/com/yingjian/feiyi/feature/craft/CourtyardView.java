package com.yingjian.feiyi.feature.craft;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import com.yingjian.feiyi.R;

/** Pan in art coordinates; hit testing always uses the current camera. */
public final class CourtyardView extends View {
    interface Entrance {void open(int index);}
    Entrance entrance;
    private static final String[] NAMES={"梅窗剪纸坊","苍山扎染坊","夜雨活字坊"};
    private static final float[] CENTERS={264,780,1280};
    private static final float[] TARGET_X={325,785,1225,1414};
    private static final float[] TARGET_Y={694,601,589,805};
    final YardCollection collection = new YardCollection();
    private final Bitmap yard;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint type=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final StudioObjects objects;
    private final Veranda wind=new Veranda();
    private final Rect bounds=new Rect(0,0,1536,1024);
    private final RectF oval=new RectF();
    private final Path silk=new Path();
    private final Shader folds=new LinearGradient(0,0,74,0,
            new int[]{0x00060b1b,0x77000b23,0x33a6cdef,0x00102541},null,Shader.TileMode.MIRROR);
    private final Shader light=new RadialGradient(0,0,1,0xafffb743,0x00ffa033,Shader.TileMode.CLAMP);
    private final Shader star=new RadialGradient(0,0,1,0xfffffaca,0x00ffb638,Shader.TileMode.CLAMP);
    private Shader shade;
    private ValueAnimator travel;
    private final float dp;
    private float camera=1,zoom,scale,center,x0,y0,from;
    private int page=1;
    private boolean moved,entering;
    private long time;
    public CourtyardView(Context context,AttributeSet attrs) {
        super(context,attrs);
        dp=getResources().getDisplayMetrics().density;
        yard=BitmapFactory.decodeResource(getResources(),R.drawable.craft_yard_v8);
        type.setTypeface(Typeface.SERIF);
        type.setTextAlign(Paint.Align.CENTER);
        type.setShadowLayer(dp*4,0,dp,0xff140900);
        objects=new StudioObjects(getResources());
        silk.moveTo(688,294);silk.lineTo(855,281);silk.lineTo(863,528);
        silk.quadTo(762,514,681,541);silk.close();
        setClickable(true);
        setFocusable(true);
        setPage(1);
    }

    int current(){return page;}
    void setPage(int index) {
        page=Math.max(0,Math.min(2,index));
        camera=page;
        setContentDescription(NAMES[page]+"，轻点进入，左右滑动切换");
        invalidate();
    }
    private void glide(int index) {
        if(entering)return;
        int dest=Math.max(0,Math.min(2,index));
        if(travel!=null)travel.cancel();
        if (dest!=page) CraftFeedback.playAt(this,CraftFeedback.SWAY,dest>page?.84f:.16f,1);
        travel=ValueAnimator.ofFloat(camera,dest);
        travel.setDuration(420);
        travel.addUpdateListener(a->{
            camera=(Float)a.getAnimatedValue();
            if(a.getAnimatedFraction()>=1)setPage(dest);
            invalidate();
        });
        travel.start();
    }

    private void push(int index) {
        if(entering || entrance==null)return;
        if(travel!=null)travel.cancel();
        setPage(index);
        entering=true;
        CraftFeedback.play(this,new int[]{CraftFeedback.SNIP,CraftFeedback.WATER,CraftFeedback.WOOD}[page]);
        travel=ValueAnimator.ofFloat(0,1);
        travel.setDuration(690);
        travel.addUpdateListener(a->{
            zoom=(Float)a.getAnimatedValue();
            invalidate();
            if(zoom>=1 && entering && isAttachedToWindow()) {
                entering=false;
                entrance.open(page);
            }
        });
        travel.start();
    }
    void backToYard(){
        if(zoom<=0 || entering)return;
        if(travel!=null) travel.cancel();
        travel=ValueAnimator.ofFloat(zoom,0);
        travel.setDuration(650);
        travel.addUpdateListener(a->{zoom=(Float)a.getAnimatedValue();invalidate();});
        travel.start();
    }
    @Override protected void onDetachedFromWindow(){
        entering=false;
        if(travel!=null)travel.cancel();
        super.onDetachedFromWindow();
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){
        shade=new LinearGradient(0,0,0,h,new int[]{0xcb100b07,0,0,0xed0c0907},
                new float[]{0,.16f,.75f,1},Shader.TileMode.CLAMP);
    }
    @Override protected void onDraw(Canvas c){
        float w=getWidth(),h=getHeight();
        float t=SystemClock.uptimeMillis()%600000*.001f;
        scale=Math.max(w/1536,h/1024);
        int i=Math.min(1,(int)camera);
        float half=w/(2*scale);
        center=Math.max(half,Math.min(1536-half,CENTERS[i]+(camera-i)*(CENTERS[i+1]-CENTERS[i])));
        c.save();
        c.translate(w/2,h/2);
        c.scale(scale,scale);
        c.translate(-center,-512);
        float advance=1+zoom*(1.1f+zoom*1.9f);
        c.translate((center-TARGET_X[page])*zoom,(512-TARGET_Y[page])*zoom);
        c.scale(advance,advance,TARGET_X[page],TARGET_Y[page]);
        p.setColor(Color.WHITE);
        c.drawBitmap(yard,null,bounds,p);
        glow(c,400,541,152+22*sin(6*t),light,175);
        glow(c,1324,159,181+24*sin(4*t),light,135);
        glow(c,1230,246,92+11*sin(7*t),light,145);
        collection.draw(c,center,t,objects);
        // Moving bands of light and individually swaying indigo fringe.
        c.save();
        c.clipPath(silk);
        c.translate(28*sin(t*2.25f),0);
        c.skew(.085f*sin(t*1.8f),0);
        p.setShader(folds);
        c.drawRect(565,273,984,550,p);
        p.setShader(null);
        c.restore();
        for(int j=0;j<49;j++){
            float x=686+j*3.6f, y=534-10*sin(j*.055f);
            float sway=(7+3*sin(j*.75f))*sin(t*3.8f-j*.13f);
            p.setColor(j%5==0?0xa3d8ecff:0xd111294f);
            p.setStrokeWidth(1.4f);
            c.drawLine(x,y-3,x+sway,y+9+j%7,p);
        }
        // Reflections live inside the lip of the vat.
        for(int j=0;j<8;j++){
            float f=(t*.63f+j*.37f)%1;
            float x=726+j*21,y=587+j%3*10,r=f*58;
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.65f);
            p.setColor(0xffbbebff);p.setAlpha((int)(175*(1-f)));
            oval.set(x-r,y-r*.21f,x+r,y+r*.21f);
            c.drawArc(oval,j*57,270,false,p);
            if(f>.62f){
                p.setAlpha((int)(162*(f-.62f)/.38f));
                float rain=y-(1-f)*270;
                c.drawLine(x+1,rain-13,x,rain,p);
            }
        }
        p.setStyle(Paint.Style.FILL);
        // Snow behind the round window, rain over the channel, and nearer windblown petals.
        for(int j=0;j<100;j++){
            float f=(t*(.072f+j%6*.019f)+j*.317f)%1;
            float x=83+(j*53%350)+11*sin(t+j),y=116+394*f;
            if((x-268)*(x-268)+(y-315)*(y-315)<36400){
                p.setColor(0xdfffffff);
                c.drawCircle(x,y,1+j%3*.65f,p);
            }
            float drop=(t*(.75f+j%4*.13f)+j*.471f)%1;
            x=530+j*97%470-18*drop;y=65+482*drop;
            p.setStrokeWidth(.95f);
            p.setColor(0x62cdf6ff);
            c.drawLine(x,y,x-1.6f,y+12+j%9,p);
            if(j%3==0){
                x=1010+j*37%516+sin(t+j)*17;
                glow(c,x,690-f*564,3+j%5,star,(int)(168*sin(f*3.14f)));
            }
        }
        wind.draw(c,t,center);
        for(int j=0;j<4;j++) {
            float pulse=(t*.72f+j*.31f)%1;
            float x=TARGET_X[j], y=TARGET_Y[j];
            glow(c,x,y,21+5*sin(t*4),star,215);
            p.setColor(0xffffedba);p.setAlpha((int)(255*(1-pulse)));
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.7f);
            c.drawCircle(x,y,8+pulse*24,p);
            p.setStyle(Paint.Style.FILL);
        }
        // Foreground boughs cross the field of view faster than the eaves.
        float shift=(780-center)*.38f;
        objects.branch(c,true,362+shift,-18,264,7+sin(1.12f*t)*3,255,false);
        objects.branch(c,false,454+shift,-22,213,6+sin(1.63f*t)*4,255,false);
        objects.branch(c,true,1726+shift,-28,225,-4+sin(1.24f*t)*3,234,false);
        // A meltwater bead hangs before falling from the eaves into the trough.
        for(int j=0;j<3;j++){
            float u=(t*.36f+j*.41f)%1;
            float x=666+j*95, y=138+445*Math.max(0,(u-.61f)/.39f)*Math.max(0,(u-.61f)/.39f);
            float r=.7f+u*2.2f;
            p.setColor(0x9fbcf1ff);
            c.drawOval(x-r,y-r*(u>.61f?3:1),x+r,y+r,p);
            p.setColor(0xfffffbde);c.drawCircle(x-.6f,y,r*.43f,p);
            if(j>0 && u<.27f){
                float q=u/.27f;
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.4f);
                p.setColor(0xffd1f4ff);p.setAlpha((int)(180*(1-q)));
                c.drawOval(x-33*q,583-6*q,x+33*q,583+6*q,p);
                p.setStyle(Paint.Style.FILL);
            }
        }
        c.restore();
        p.setColor(Color.WHITE);p.setShader(shade);c.drawRect(0,0,w,h,p);p.setShader(null);
        if(zoom<1) {
            float unit=Math.min(dp,h/610);
            type.setTextSize(27*unit);type.setColor(0xfffff1ca);
            type.setLetterSpacing(.14f);
            for(int j=0;j<3;j++){
                float distance=j-camera;
                if(Math.abs(distance)>=1)continue;
                type.setAlpha((int)(255*(1-Math.abs(distance))*(1-zoom)));
                c.drawText(NAMES[j],w*.5f+distance*w*.72f,h-unit*90,type);
            }
            type.setLetterSpacing(.05f);
            type.setTextSize(13*unit);type.setAlpha((int)(230*(1-zoom)));
            c.drawText(collection.has(page) ? "点作品赏作  ·  点案台进入" : "左右滑动选工坊  ·  轻点器物进入",w/2,h-58*unit,type);
            for(int j=0;j<3;j++){
                float x=w/2+unit*22*(j-1);
                p.setColor(0xffffdd98);p.setAlpha((int)((1-zoom)*(255-160*Math.min(1,Math.abs(camera-j)))));
                c.save();c.rotate(45,x,h-29*unit);
                c.drawRect(x-3*unit,h-32*unit,x+3*unit,h-26*unit,p);
                c.restore();
            }
        }
        if(LanternGallery.canAnimate(this))postInvalidateOnAnimation();
    }
    private float sin(float x){return (float)Math.sin(x);}
    private void glow(Canvas c,float x,float y,float r,Shader shader,int opacity){
        c.save();c.translate(x,y);c.scale(r,r);
        p.setShader(shader);p.setAlpha(opacity);c.drawCircle(0,0,1,p);p.setShader(null);c.restore();
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(focus)invalidate();
    }
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(visibility==VISIBLE)postInvalidateOnAnimation();
    }
    @Override public boolean performClick(){super.performClick();push(page);return true;}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(entering)return true;
        if(zoom>0) {
            if(e.getActionMasked()!=MotionEvent.ACTION_DOWN) return true;
            if(travel!=null)travel.cancel();
            zoom=0;
            invalidate();
        }
        float x=e.getX(),y=e.getY(),dx=x-x0;
        if(scale>0) wind.touch(center+(x-getWidth()/2f)/scale,512+(y-getHeight()/2f)/scale,
                e.getActionMasked()==MotionEvent.ACTION_DOWN,
                e.getActionMasked()==MotionEvent.ACTION_UP || e.getActionMasked()==MotionEvent.ACTION_CANCEL);
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN -> {
                if(travel!=null)travel.cancel();
                x0=x;y0=y;from=camera;moved=false;time=e.getEventTime();
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                moved |= Math.hypot(dx,y-y0)>ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if(moved){camera=Math.max(0,Math.min(2,from-dx/getWidth()));invalidate();}
            }
            case MotionEvent.ACTION_CANCEL -> glide(page);
            case MotionEvent.ACTION_UP -> {
                if(moved || Math.abs(dx)>12*dp) {
                    boolean fling=Math.abs(dx)>getWidth()*.22f || (Math.abs(dx)>24*dp && e.getEventTime()-time<320);
                    glide(fling?Math.round(from)+(dx<0?1:-1):Math.round(camera));
                } else {
                    float worldX=center+(x-getWidth()*.5f)/scale,worldY=512+(y-getHeight()*.5f)/scale;
                    CraftWorks.SavedWork work=collection.hit(worldX,worldY);
                    if(work!=null && getContext() instanceof CraftWorkshopActivity host) {
                        LanternGallery.show(host,work);
                    } else if(worldX>1280 && worldY>710 && worldY<900)entrance.open(3);
                    else if(y>getHeight()*.82f)performClick();
                    else if(worldY>=228 && worldY<=878)push(worldX<506?0:worldX<1030?1:2);
                    else glide(page);
                }
            }
        }
        return true;
    }
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n){
        super.onInitializeAccessibilityNodeInfo(n); n.setScrollable(true);
        if(page<2)n.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
        if(page>0)n.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
    }
    @Override public boolean performAccessibilityAction(int action, android.os.Bundle args){
        if(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD){
            glide(page+(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD?1:-1)); return true;
        }
        return super.performAccessibilityAction(action,args);
    }
}
