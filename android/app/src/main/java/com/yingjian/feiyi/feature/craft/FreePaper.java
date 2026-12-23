package com.yingjian.feiyi.feature.craft;

import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;

/** A separate free-cut surface keeps the original two-fold lesson and its gesture checks intact. */
final class FreePaper {
    final FoldStack paper = new FoldStack();
    private final PaperCutView view;
    private final WorkshopAtmosphere air;
    private final StudioLight lighting = new StudioLight();
    private final OpeningFlight flight = new OpeningFlight();
    private final PaperCutRenderer renderer;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path stroke = new Path();
    private final float[] points = new float[900];
    private int size;
    private float level, reveal, side, angle, length;
    private float zoom=1,offsetX,offsetY, midX,midY,span;
    private boolean pinch, pulling;
    boolean folding=true;
    private boolean held;
    private float edgeX,edgeY,normalX,normalY,extent,turn;
    private FoldStack preview;
    private final Paint guide=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final PathMeasure edge=new PathMeasure();
    private final float[] pt=new float[2];

    void selectFold(boolean fold) {
        if(busy() || pulling || held || open || (fold && !canFold()))return;
        resetZoom();
        folding=fold;
        changed.run();
        view.invalidate();
    }

    // Keep the pending fold separate so cancellation or rotation never commits a partial gesture.
    private boolean bend(MotionEvent e) {
        float x=e.getX(),y=e.getY();
        int action=e.getActionMasked();
        RectF b=paper.bounds[paper.count()];
        float scale=paper.scale(paper.count(),side);
        if(action==MotionEvent.ACTION_DOWN){
            float u=(x-view.getWidth()/2f)/scale+b.centerX();
            float v=(y-view.getHeight()/2f)/scale+b.centerY();
            float slack=view.getResources().getDisplayMetrics().density*12/scale;
            Path contact=new Path();
            contact.addCircle(u,v,slack,Path.Direction.CW);
            if(contact.op(paper.blanks[paper.count()],Path.Op.INTERSECT) && !contact.isEmpty()){
                held=true;
                turn=0;
                edgeX=x;edgeY=y;
                view.getParent().requestDisallowInterceptTouchEvent(true);
                air.react(x,y);
            }
            return true;
        }
        if(!held)return true;
        if(action==MotionEvent.ACTION_MOVE){
            float dx=x-edgeX,dy=y-edgeY;
            if(preview==null) {
                if(Math.hypot(dx,dy)<side*.055f)return true;
                int octant=Math.floorMod((int)Math.round(Math.atan2(-dy,-dx)*4/Math.PI),8);
                int kind=new int[]{1,2,0,7,4,5,3,6}[octant];
                normalX=(float)Math.cos(octant*Math.PI/4);
                normalY=(float)Math.sin(octant*Math.PI/4);
                FoldStack next=new FoldStack();
                for(int k:paper.directions())next.fold(k);
                next.fold(kind);
                FoldStack.Step step=next.steps.get(paper.count());
                float origin=((edgeX-view.getWidth()/2f)/scale+b.centerX())*normalX
                        +((edgeY-view.getHeight()/2f)/scale+b.centerY())*normalY;
                if(origin<step.pivot)return true;
                extent=Math.max(side*.16f,2*(origin-step.pivot)*scale);
                preview=next;
            }
            float travel=-(dx*normalX+dy*normalY);
            float nextTurn=Math.max(0,Math.min(.985f,travel/extent));
            if(turn<.18f && nextTurn>=.18f) CraftFeedback.playAt(view,CraftFeedback.PAPER,x/view.getWidth(),.6f);
            turn=nextTurn;
            view.invalidate();
        } else if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL || action==MotionEvent.ACTION_POINTER_DOWN){
            held=false;
            if(preview!=null) {
                boolean keep=action==MotionEvent.ACTION_UP && turn>=.48f;
                float from=turn;
                int kind=preview.steps.get(paper.count()).kind;
                animation=new CraftMotion(view,260,t->{
                    turn=from+((keep?1:0)-from)*CraftMotion.ease(t);
                },()->{
                    if(keep)paper.fold(kind);
                    preview=null;
                    turn=0;
                    level=paper.count();
                    animation=null;
                    if(paper.count()>=FoldStack.LIMIT)folding=false;
                    changed.run();
                });
                if(keep)CraftFeedback.play(view,CraftFeedback.PAPER);
            }
        }
        return true;
    }

    private void grips(Canvas c,float t){
        if(!folding || open || held || busy())return;
        float s=paper.scale(level,side);
        RectF b=paper.bounds[paper.count()];
        edge.setPath(paper.blanks[paper.count()],true);
        float dp=view.getResources().getDisplayMetrics().density;
        for(int j=0;j<4;j++) {
            edge.getPosTan(edge.getLength()*j/4,pt,null);
            float px=view.getWidth()*.5f+(pt[0]-b.centerX())*s;
            float py=view.getHeight()*.5f+(pt[1]-b.centerY())*s;
            guide.setStyle(Paint.Style.FILL);
            guide.setColor(0xffffe4ae);c.drawCircle(px,py,4*dp,guide);
            guide.setStyle(Paint.Style.STROKE);guide.setStrokeWidth(dp);
            guide.setColor(0xafffe4ae);c.drawCircle(px,py,(9+2*(float)Math.sin(t*4))*dp,guide);
        }
    }
    private float pullStart, progress;
    private final Paint tab = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float tabY(){
        return view.getHeight()*.75f + side*.25f;
    }

    private void drawPull(Canvas c, float t) {
        if (open || busy() || paper.cuts.isEmpty() || zoom!=1 || size>0 || pinch || pulling) return;
        float dp=view.getResources().getDisplayMetrics().density;
        float cx=view.getWidth()*.5f, y=tabY();
        if(view.getHeight()-side < 62*dp) return;
        c.save();
        c.translate(cx,y);
        c.scale(dp,dp);
        tab.setColor(0xd937160c);
        c.drawRoundRect(-53,-15,53,15,15,15,tab);
        tab.setColor(0xffffdf9e);
        tab.setTextAlign(Paint.Align.CENTER);
        tab.setTextSize(13);
        c.drawText("上拉展开",7,4.3f,tab);
        tab.setStrokeWidth(1.5f);
        tab.setStrokeCap(Paint.Cap.ROUND);
        float rise=(float)Math.sin(t*5)*2;
        c.drawLine(-34,2+rise,-29,-3+rise,tab);
        c.drawLine(-29,-3+rise,-24,2+rise,tab);
        c.restore();
    }

    private void trackPull(float y) {
        progress=Math.max(0,Math.min(1,(pullStart-y)/(side*.65f)));
        float raw=paper.count()*(1-Math.min(1,progress*1.24f));
        level=raw;
        reveal=CraftMotion.ease((progress-.46f)/.54f);
        view.invalidate();
    }

    private void releasePull(boolean finish) {
        pulling=false;
        float from=progress;
        animation=new CraftMotion(view,(long)(210+(finish?1-from:from)*(360+220*paper.count())),t->{
            float f=from+((finish?1:0)-from)*CraftMotion.ease(t);
            trackPull(pullStart-f*side*.65f);
        },()->{
            if(finish) CraftFeedback.play(view,CraftFeedback.BLOOM);
            open=finish;
            level=finish?0:paper.count();
            reveal=finish?1:0;
            animation=null;
            changed.run();
        });
        if(finish)CraftFeedback.play(view,CraftFeedback.ROLL);
        changed.run();
    }
    boolean open;
    private CraftMotion animation;
    Runnable changed = ()->{}, invalid = ()->{};

    FreePaper(PaperCutView owner,WorkshopAtmosphere air,PaperCutRenderer renderer) {
        view=owner;
        this.air=air;
        this.renderer=renderer;
    }

    void restore(int[] folds,ArrayList<float[]> cuts,boolean opened) {
        paper.restore(folds,cuts);
        open=opened;
        folding=cuts.isEmpty() && paper.count()<FoldStack.LIMIT;
        level=open ? 0 : paper.count();
        reveal=open ? 1 : 0;
    }

    boolean busy() { return animation!=null; }
    boolean canFold() {return !busy() && !open && paper.cuts.isEmpty() && paper.count()<FoldStack.LIMIT;}
    void resetZoom() {zoom=1;offsetX=offsetY=0;size=0;}
    void cancel() {if(animation!=null) animation.cancel();}

    void undo() {
        if(busy() || open || pulling || held)return;
        if(!paper.cuts.isEmpty()){
            paper.undo();
            changed.run();
        } else if(paper.count()>0) animate(paper.count()-1,false,510,paper::undo);
    }

    void toggle() {
        if(!busy() && !pulling && !paper.cuts.isEmpty())
            animate(open ? paper.count() : 0,!open,540+paper.count()*415,()->{});
    }

    private void animate(float end,boolean show,int duration,Runnable done) {
        resetZoom();
        float from=level,old=reveal;
        open=show;
        CraftFeedback.play(view,show?CraftFeedback.ROLL:CraftFeedback.PAPER);
        animation=new CraftMotion(view,duration,t->{
            float u=Math.min(1,show?t*1.29f:old==1 ? Math.max(0,(t-.21f)/.79f):t);
            float raw=from+(end-from)*u;
            float base=(float)Math.floor(raw);
            level=base+CraftMotion.ease(raw-base);
            reveal=show?CraftMotion.ease((t-.55f)/.45f):old*(1-CraftMotion.ease(t*3));
        },()->{
            animation=null;
            if(show) CraftFeedback.play(view,CraftFeedback.BLOOM);
            level=end;
            reveal=show?1:0;
            done.run();
            changed.run();
        });
        changed.run();
    }

    void draw(Canvas c) {
        float w=view.getWidth(), h=view.getHeight(), t=air.time();
        side=Math.min(w*.83f,h*.82f);
        if(side<=0)return;
        air.draw(c,view,reveal);
        t=air.time();
        renderer.liftLight=air.focus()*.55f+.6f*(float)Math.sin(reveal*Math.PI);
        if(reveal<1)renderer.air(c,w,h,t);
        if(reveal>0)air.outlook(c,w,h,reveal);
        c.save();
        c.clipRect(0,0,w,h);
        c.translate(w/2+offsetX,h/2+offsetY);
        c.scale(zoom,zoom);
        if(reveal>0) {
            c.save();
            c.scale(side/2,side/2);
            renderer.backlight(c,paper.stages[0],.48f+.52f*reveal,t,air.panX(),air.panY());
            c.restore();
        }
        if(size==0 && !pinch && !held && preview==null && zoom==1) {
            float wind=(float)Math.sin(t*2.1);
            float crest=(float)Math.sin(reveal*Math.PI);
            c.translate(-air.panX()*w*.24f*reveal,h*(.009f*wind-.18f*air.panY()*reveal-.055f*crest));
            c.rotate(wind*(.8f+1.6f*reveal)-13*air.panX()*reveal);
            c.skew(.016f*wind+.13f*air.panX()*reveal,.008f*(float)Math.cos(t*2.4));
            c.scale(1+.11f*crest,1+.11f*crest);
        }
        float factor=paper.scale(level,side);
        if(preview!=null)preview.draw(c,renderer,paper.count()+turn,t,side,paint);
        else paper.draw(c,renderer,level,t,side,paint);
        if(size>=4) {
            float unit=1/(zoom*factor);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(unit*w*.014f);
            paint.setColor(0x7f360a06);
            c.drawPath(stroke,paint);
            paint.setStrokeWidth(unit*w*.004f);
            paint.setColor(0xffffd59c);
            c.drawPath(stroke,paint);
            paint.setStyle(Paint.Style.FILL);
            lighting.chips(c,points[size-2],points[size-1],angle,side*unit,t);
            c.translate(points[size-2],points[size-1]);
            c.scale(side*unit,side*unit);
            renderer.scissors(c,0,0,angle,length,t);
        }
        c.restore();
        lighting.reveal(c,view,reveal,t);
        flight.offcuts(c, w, h, side, reveal, t);
        if(reveal>0)air.foreground(c,w,h,reveal);
        grips(c,t);
        air.drawReaction(c,w);
        drawPull(c,t);
        // A backlit proof reconstructs all mirrored cuts without unfolding the working sheet.
        if(!folding && !open && !pulling && !pinch && !busy() && !paper.cuts.isEmpty()
                && paper.count()>0 && h-side > w*.25f) {
            float r=Math.min(w*.108f,(h-side)*.205f);
            float cx=r+w*.043f, cy=(h-side)*.27f;
            c.save();
            c.translate(cx,cy);
            guide.setStyle(Paint.Style.FILL);
            guide.setColor(0x620b0702);c.drawCircle(1,r*.09f,r*1.1f,guide);
            guide.setColor(0xfff9c473);c.drawCircle(0,0,r*1.055f,guide);
            guide.setColor(0xff532710);c.drawCircle(0,0,r*1.03f,guide);
            guide.setColor(0xffffe9b5);c.drawCircle(0,0,r*.957f,guide);
            c.scale(r*.646f,r*.646f);
            guide.setColor(0xffad1b0a);c.drawPath(paper.stages[0],guide);
            c.restore();
        }
    }

    private void append(float px,float py) {
        RectF b=paper.bounds[paper.count()];
        float scale=paper.scale(level,side)*zoom;
        float x=(px-view.getWidth()*.5f-offsetX)/scale+b.centerX();
        float y=(py-view.getHeight()*.5f-offsetY)/scale+b.centerY();
        x=Math.max(b.left,Math.min(b.right,x));
        y=Math.max(b.top,Math.min(b.bottom,y));
        if(size==0) stroke.moveTo(x,y);
        else {
            float dx=x-points[size-2],dy=y-points[size-1];
            float distance=(float)Math.hypot(dx,dy);
            if(distance*scale<2)return;
            if(size>=points.length)size-=2;
            length+=distance*scale/side;
            angle=(float)Math.toDegrees(Math.atan2(dy,dx));
            stroke.lineTo(x,y);
        }
        points[size++]=x;points[size++]=y;
    }

    boolean touch(MotionEvent e) {
        if(busy() || side<=0)return false;
        int action=e.getActionMasked();
        if(folding && canFold())return bend(e);
        if(pulling) {
            if(action==MotionEvent.ACTION_MOVE)trackPull(e.getY());
            else if(action==MotionEvent.ACTION_CANCEL || action==MotionEvent.ACTION_POINTER_DOWN)releasePull(false);
            else if(action==MotionEvent.ACTION_UP)releasePull(progress>.28f);
            return true;
        }
        if(action==MotionEvent.ACTION_DOWN) {
            view.getParent().requestDisallowInterceptTouchEvent(true);
            pinch=false;
            size=0;
            length=0;
            stroke.rewind();
            air.react(e.getX(),e.getY());
            float dp=view.getResources().getDisplayMetrics().density;
            if(!open && !paper.cuts.isEmpty() && zoom==1 && view.getHeight()-side>=62*dp &&
                    Math.abs(e.getX()-view.getWidth()*.5f)<65*dp && Math.abs(e.getY()-tabY())<22*dp) {
                pulling=true;
                progress=0;
                pullStart=e.getY();
            } else if(!open)append(e.getX(),e.getY());
        } else if(e.getPointerCount()>=2) {
            float mx=(e.getX(0)+e.getX(1)-view.getWidth())*.5f;
            float my=(e.getY(0)+e.getY(1)-view.getHeight())*.5f;
            float r=Math.max(1,(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1)));
            if(pinch && action==MotionEvent.ACTION_MOVE) {
                float next=Math.max(1,Math.min(4,zoom*r/span));
                float limit=side*(next-1)*.5f;
                offsetX=Math.max(-limit,Math.min(limit,mx-(midX-offsetX)*next/zoom));
                offsetY=Math.max(-limit,Math.min(limit,my-(midY-offsetY)*next/zoom));
                zoom=next;
            }
            pinch=true; size=0; midX=mx;midY=my;span=r;
        } else if(action==MotionEvent.ACTION_CANCEL) {
            size=0; pinch=false;
        } else if(pinch && action==MotionEvent.ACTION_UP) {
            pinch=false;
        } else if(!open && !pinch && size>0) {
            float priorLength=length;
            for(int i=0;i<e.getHistorySize();i++)append(e.getHistoricalX(i),e.getHistoricalY(i));
            append(e.getX(),e.getY());
            if(length>priorLength && size>=6)
                CraftFeedback.playAt(view,CraftFeedback.SNIP,e.getX()/view.getWidth(),.73f);
            if(action==MotionEvent.ACTION_UP) {
                float tolerance=view.getResources().getDisplayMetrics().density*21/(paper.scale(level,side)*zoom);
                if(paper.cut(points,size,tolerance,air.time())) {
                    CraftFeedback.play(view,CraftFeedback.SNIP);
                    changed.run();
                } else invalid.run();
                size=0;
            }
        }
        return true;
    }
}
