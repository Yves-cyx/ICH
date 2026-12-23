package com.yingjian.feiyi.feature.craft;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import com.yingjian.feiyi.R;
import static com.yingjian.feiyi.feature.craft.CraftWorks.Kind;
import static java.lang.Math.*;

/** Full-screen viewing of the original transparent cut, dye or print. Never modifies the PNG. */
final class LanternGallery extends View {
    private static final int GOLD=0xfff6cd84, DARK=0xff361b11, N=24;
    private final Dialog dialog;
    private final Kind kind;
    private final View source;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Bitmap image, yard;
    private final RectF bounds=new RectF();
    private final Rect crop=new Rect();
    private final float[] xy=new float[(N+1)*(N+1)*2];
    private final int[] shades=new int[xy.length/2];
    private final Shader halo=new RadialGradient(0,0,1,new int[]{0xffffe4a6,0x92ffc45d,0x00ff9724},null,Shader.TileMode.CLAMP);
    private final StudioObjects objects;
    private final Shader paperGlow=new RadialGradient(0,0,165,
            new int[]{0xfffff9d6,0xffffdc95,0xffdb8837},new float[]{0,.71f,1},Shader.TileMode.CLAMP);
    private final Shader satinLight=new LinearGradient(-185,12,181,-12,
            new int[]{0x661a0c0a,0x25ffcc73,0x44141012,0x22ffffa4,0x55170d0c},null,Shader.TileMode.CLAMP);
    private final ColorFilter shade=new PorterDuffColorFilter(0xff320e05,PorterDuff.Mode.SRC_IN);
    private float t,scale=1,tx,ty,gx,gy,x,y,vx,vy,held,opening=.06f,goal=1,initial,previous;
    private boolean dragging, sounded;
    private long last;
    private boolean adjusted;
    private final Shader maskTop=new LinearGradient(0,0,0,1,0xf20d0a08,0x000d0a08,Shader.TileMode.CLAMP);
    private final Shader maskBottom=new LinearGradient(0,0,0,1,0x000b0908,0xff0b0908,Shader.TileMode.CLAMP);
    private final Shader curl=new LinearGradient(0,0,0,1,0x003c1b07,0xa0441e04,Shader.TileMode.CLAMP);

    static void show(Activity owner, CraftWorks.SavedWork work) {
        if(owner.isDestroyed()||owner.isFinishing())return;
        new Thread(()->{
            Bitmap bmp=CraftWorks.decodeImage(work.file(),1440);
            BitmapFactory.Options opts=new BitmapFactory.Options();
            opts.inSampleSize=2;
            opts.inScaled=false;
            Bitmap bg=BitmapFactory.decodeResource(owner.getResources(),R.drawable.craft_yard_v8,opts);
            owner.runOnUiThread(()->{
                if(owner.isDestroyed()||owner.isFinishing())return;
                if(bmp==null) {
                    Toast.makeText(owner,R.string.craft_work_read_failed,Toast.LENGTH_SHORT).show();
                    return;
                }
                new LanternGallery(owner,work,bmp,bg).dialog.show();
            });
        },"craft-display").start();
    }

    private LanternGallery(Activity owner,CraftWorks.SavedWork work,Bitmap bmp,Bitmap bg){
        super(owner);
        objects=new StudioObjects(owner.getResources());
        image=bmp;
        yard=bg;
        String name=work.file().getName();
        kind=name.startsWith(Kind.PAPER.key+"-")?Kind.PAPER:name.startsWith(Kind.DYE.key+"-")?Kind.DYE:Kind.TYPE;
        boolean library=owner instanceof CraftWorkshopActivity;
        source=owner.findViewById(library?R.id.courtyard:kind==Kind.PAPER?R.id.paper_canvas:
                kind==Kind.DYE?R.id.fabric:R.id.printing_bench);
        dialog=new Dialog(owner,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        dialog.setOwnerActivity(owner);
        dialog.getWindow().setNavigationBarColor(0xff0e0c0b);
        FrameLayout root=new FrameLayout(owner);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(0xff0e0c0b);
        root.addView(this);
        String heading=switch(kind){case PAPER->"灯 下 窗 花";case DYE->"风 起 靛 蓝";case TYPE->"墨 香 成 卷";};
        String hint=switch(kind){case PAPER->"在窗花上移动手指，借灯看影";case DYE->"轻拉布面，松手看它随风舒展";case TYPE->"上下拖动，收起或展开画卷";};
        setContentDescription(heading+"，"+hint);
        LinearLayout footer=new LinearLayout(owner);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setGravity(Gravity.CENTER);
        footer.addView(label(heading,24,0xffffe4b1));
        footer.addView(label(hint,14,0xffe0cfb5));
        LinearLayout row=new LinearLayout(owner);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0,dp(14),0,dp(12));
        action(row,library?"回到庭院":"继续创作",v->dialog.dismiss());
        Runnable export=owner instanceof CraftWorkshopActivity host?()->{
            dialog.dismiss();
            host.exportWork(work);
        }:null;
        action(row,"查看原图",v->CraftWorks.showPreview(owner,work,export));
        if(export!=null)action(row,"导出 PNG",v->export.run());
        footer.addView(row);
        root.addView(footer,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        TextView caption=label((library?"掌 灯 赏 作":"已存到工坊")+"   /   "+work.title(),13,0xffffe3b1);
        caption.setPadding(0,dp(30),0,0);
        root.addView(caption,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        dialog.setContentView(root);
        if(owner instanceof androidx.lifecycle.LifecycleOwner lifecycle){
            androidx.lifecycle.LifecycleEventObserver observer=(s,event)->{
                if(event==androidx.lifecycle.Lifecycle.Event.ON_DESTROY)dialog.dismiss();
            };
            lifecycle.getLifecycle().addObserver(observer);
            dialog.setOnDismissListener(d->lifecycle.getLifecycle().removeObserver(observer));
        }
    }

    private int dp(int n){return round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String s,int size,int color){
        TextView v=new TextView(getContext());
        v.setText(s);v.setTextSize(size);v.setGravity(Gravity.CENTER);
        v.setTextColor(color);v.setLetterSpacing(.035f);v.setTypeface(Typeface.SERIF);
        v.setShadowLayer(dp(4),0,2,0xff100900);
        return v;
    }
    private void action(LinearLayout row,String s,OnClickListener listener){
        TextView v=label(s,15,GOLD);
        v.setBackgroundResource(android.R.drawable.list_selector_background);
        v.setOnClickListener(listener);
        row.addView(v,new LinearLayout.LayoutParams(0,dp(50),1));
    }
    private static float wave(float v){return (float)sin(v);}
    private static float clamp(float a,float l,float r){return max(l,min(a,r));}
    private void sound(int id,float gain){
        if(source!=null) CraftFeedback.playAt(source,id,clamp(.5f+tx/400,0,1),gain);
    }
    // A system alert can steal input focus while the app remains fully visible.
    // Pause just the covered studio, not the visible gallery.
    static boolean canAnimate(View studio) {
        return studio.getWindowVisibility()==VISIBLE && studio.isShown()
                && studio.getTag(R.id.craft_gallery_open)==null;
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        if(source!=null)source.setTag(R.id.craft_gallery_open,Boolean.TRUE);
    }
    @Override protected void onDetachedFromWindow(){
        if(source!=null){
            source.setTag(R.id.craft_gallery_open,null);
            if(source.getParent() instanceof WorkshopStage stage)stage.invalidate();
            source.invalidate();
        }
        super.onDetachedFromWindow();
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        last=0;
        if(focus)invalidate();
        else dragging=false;
    }
    @Override protected void onDraw(Canvas c){
        long now=SystemClock.uptimeMillis();
        float elapsed=last==0?0:(now-last)*.001f;
        last=now;
        t+=elapsed;
        if(!sounded && t>.23f){
            sound(kind==Kind.PAPER?CraftFeedback.BLOOM:kind==Kind.TYPE?CraftFeedback.ROLL:CraftFeedback.CLOTH,1);
            sounded=true;
        }
        // Entry follows elapsed time. Only the spring uses bounded substeps on slow devices.
        if(!adjusted) opening=.06f+.94f*(1-(float)pow(1-min(1,t/1.32f),3));
        float a=kind==Kind.PAPER?tx:tx-gx,b=kind==Kind.PAPER?ty:ty-gy;
        float k=dragging?265:44,friction=dragging?24:6;
        for(float remaining=min(.32f,elapsed);remaining>0;remaining-=.012f){
            float dt=min(.012f,remaining);
            held+=((dragging?1:0)-held)*dt*9;
            vx+=((dragging?a:0)-x)*k*dt;
            vy+=((dragging?b:0)-y)*k*dt;
            vx*=1/(1+friction*dt);vy*=1/(1+friction*dt);
            x+=vx*dt;y+=vy*dt;
            if(adjusted)opening+=(goal-opening)*dt*(dragging?26:8);
        }
        float w=getWidth(),h=getHeight();
        scale=min(w/412f,h/680f);
        float center=h*.438f;
        p.setColor(Color.WHITE);
        if(yard!=null){
            int width=min(yard.getWidth(),round(yard.getHeight()*w/h));
            int left=round((yard.getWidth()-width)*(kind==Kind.PAPER?0:kind==Kind.DYE?.5f:1));
            crop.set(left,0,left+width,yard.getHeight());
            float margin=.036f+.094f*(float)exp(-t*2.6f);
            bounds.set(-w*margin,-h*margin,w*(1+margin),h*(1+margin));
            bounds.offset(w*(.013f*wave(.65f*t)-.000105f*x),h*(.009f*wave(.5f*t)-.00008f*y));
            c.drawBitmap(yard,crop,bounds,p);
        }
        c.drawColor(kind==Kind.DYE?0x9b031222:0x94150904);
        c.save();c.translate(w/2,center);c.scale(scale,scale);
        float bottom=(h-center)/scale,top=-center/scale;
        glow(c,0,0,305,kind==Kind.DYE?52:111);
        if(kind==Kind.PAPER)objects.branch(c,true,237+x*.12f,top-18,210,-8+wave(1.3f*t)*3,239,false);
        if(kind==Kind.DYE)objects.branch(c,false,-245+x*.15f,top-24,226,5+wave(1.9f*t)*4,238,false);
        if(kind==Kind.TYPE){
            glow(c,63+wave(t)*3,top+149,121,139+(int)(31*wave(7*t)));
            glow(c,-148,top+340,100,112+(int)(36*wave(6*t)));
        }
        for(int i=0;i<48;i++){
            float r=.45f+i%5*.19f;
            p.setColor(GOLD);p.setAlpha((int)(96+86*wave(t*1.6f+i)));
            c.drawCircle((i*89%444)-222+wave(t*.73f+i)*13,280-((t*(7+i%8)+i*43)%570),r,p);
        }
        float rise=1-(float)exp(-t*4.3f)*(float)cos(t*3.8f);
        c.save();c.translate(0,(rise-1)*90);
        if(kind==Kind.PAPER) lantern(c,top);
        else if(kind==Kind.DYE) textile(c,top);
        else scroll(c,top);
        c.restore();
        wash(c,top,top+142,maskTop);
        wash(c,bottom-246,bottom-88,maskBottom);
        box(c,-500,bottom-88,500,bottom+1,0xff0b0908);
        c.restore();
        if(getWindowVisibility()==VISIBLE && isShown())postInvalidateOnAnimation();
    }

    private void wash(Canvas c,float a,float b,Shader shader){
        c.save();c.translate(0,a);c.scale(1,b-a);
        p.setShader(shader);box(c,-500,0,500,1,Color.WHITE);p.setShader(null);c.restore();
    }
    private void glow(Canvas c,float cx,float cy,float r,int alpha){
        c.save();c.translate(cx,cy);c.scale(r,r);
        p.setShader(halo);p.setAlpha(alpha);c.drawCircle(0,0,1,p);p.setShader(null);c.restore();
    }
    private void box(Canvas c,float l,float t,float r,float b,int col){p.setColor(col);c.drawRect(l,t,r,b,p);}
    private void line(Canvas c,float x,float y,float u,float v,float width,int col){
        p.setColor(col);p.setStrokeWidth(width);c.drawLine(x,y,u,v,p);
    }
    private void disc(Canvas c,float x,float y,float r,int col){p.setColor(col);c.drawCircle(x,y,r,p);}
    private void lantern(Canvas c,float top){
        c.rotate(wave(t*1.4f)*1.25f+x*.028f,0,top);
        for(int s=-1;s<=1;s+=2){
            line(c,0,top-90,s*98,-151,2,GOLD);
            line(c,0,top-90,s*95,-151,.6f,GOLD);
        }
        float lx=x+wave(t*1.35f)*36,ly=y+wave(t*1.8f)*18;
        glow(c,lx,ly,260,(int)(130+held*85));
        disc(c,3,8,193,0x77220c02);
        p.setAlpha(255);p.setShader(paperGlow);
        c.drawCircle(0,0,160,p);p.setShader(null);
        for(int i=-10;i<=10;i++){
            float r=(float)sqrt(158*158-i*i*225);
            line(c,i*15,-r,i*15,r,.7f,0x1a8c4116);
        }
        glow(c,lx,ly,180,238);
        bounds.set(-110,-110,110,110);
        p.setColorFilter(shade);
        for(int j=3;j>=1;j--){
            c.save();c.translate(-lx*.047f*j,4-ly*.047f*j);
            p.setAlpha(36);c.drawBitmap(image,null,bounds,p);c.restore();
        }
        p.setColorFilter(null);p.setAlpha(255);c.drawBitmap(image,null,bounds,p);
        glow(c,lx,ly,75,(int)(30+held*105));
        for(int i=-1;i<=1;i++)
            objects.pendant(c,i*94,i==0?175:148,i==0?78:60,wave(t*2+i)*6-x*.04f);
        objects.ring(c,194);
    }

    private void textile(Canvas c,float top){
        for(int s=-1;s<=1;s+=2)line(c,s*156,top-98,s*156,-159,2,GOLD);
        objects.rail(c,true,0,-159,374,255);
        for(int row=0,i=0;row<=N;row++)for(int col=0;col<=N;col++,i++){
            float u=(float)col/N,v=(float)row/N;
            float px=(u-.5f)*307,py=-150+v*307;
            float dx=px-gx,dy=py-gy;
            float pull=(float)exp(-(dx*dx+dy*dy)/19000f)*min(1,v*4);
            float phase=u*13-2.6f*t+v*2+pull*.026f*x;
            float ripple=wave(phase*1.6f+t);
            xy[2*i]=px+v*(13*wave(t*1.7f-v*3)+4*wave(phase))+clamp(x,-90,90)*pull;
            xy[2*i+1]=py+v*(6*wave(phase)+ripple*3)+clamp(y,-90,90)*pull;
            int value=(int)clamp(217+v*(31*wave(phase+1.55f)+14*ripple)+pull*(x*.12f-y*.25f),122,255);
            shades[i]=Color.rgb(value,value,min(255,value+8));
        }
        p.setAlpha(255);c.drawBitmapMesh(image,N,N,xy,0,shades,0,p);
        for(int i=0;i<=N;i++){
            int j=2*(N*(N+1)+i);
            if(i%6==0) {
                box(c,xy[2*i]-3,-166,xy[2*i]+3,-141,DARK);
                box(c,xy[2*i]-2,-165,xy[2*i]+2,-142,GOLD);
                if(i%12==0)objects.pendant(c,xy[j],xy[j+1]-3,42,wave(t*2+i)*10+vx*.035f);
            }
            if(i<N)line(c,xy[j],xy[j+1],xy[j+2],xy[j+3],1.5f,GOLD);
        }
        if(held>.02f)glow(c,tx,ty,84,(int)(held*88));
    }

    private void scroll(Canvas c,float top){
        float y0=-198,end=y0+396*opening;
        line(c,-123,y0,0,top-65,1.6f,GOLD);line(c,123,y0,0,top-65,1.6f,GOLD);
        c.save();c.clipRect(-158,y0,158,end);
        box(c,-152,y0,152,200,0xff153b39);
        objects.silk(c,-152,y0,152,200);
        p.setShader(satinLight);box(c,-152,y0,152,200,Color.WHITE);p.setShader(null);
        box(c,-134,-178,134,178,GOLD);box(c,-131,-175,131,175,DARK);
        bounds.set(-129,-172,129,172);p.setAlpha(255);
        c.drawBitmap(image,null,bounds,p);
        glow(c,wave(t*.78f)*83,end-72,117,52);
        wash(c,end-29,end,curl);
        c.restore();
        objects.pendant(c,0,end+1,58,vy*.012f+wave(t*2)*6);
        objects.rail(c,false,0,y0,356,255);
        objects.rail(c,false,0,end,356,255);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        tx=clamp((e.getX()-getWidth()*.5f)/scale,-175,175);
        ty=clamp((e.getY()-getHeight()*.438f)/scale,-205,219);
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN -> {
                dragging=true;gx=tx;gy=ty;initial=previous=opening;
                if(kind==Kind.TYPE) {adjusted=true;goal=opening;}
                sound(kind==Kind.PAPER?CraftFeedback.SWAY:kind==Kind.DYE?CraftFeedback.CLOTH:CraftFeedback.ROLL,.8f);
            }
            case MotionEvent.ACTION_MOVE -> {
                if(kind==Kind.TYPE){
                    goal=clamp(initial+(ty-gy)/330,.075f,1);
                    if(abs(previous-goal)>.22f){sound(CraftFeedback.ROLL,.6f);previous=goal;}
                }
            }
            case MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_UP -> {
                dragging=false;
                if(kind==Kind.TYPE){
                    if(abs(ty-gy)<6 && e.getActionMasked()==MotionEvent.ACTION_UP) goal=initial>.6f?.075f:1;
                    else if(goal>.84f)goal=1;
                }else if(kind==Kind.DYE)sound(CraftFeedback.SWAY,.7f);
                if(e.getActionMasked()==MotionEvent.ACTION_UP)performClick();
            }
            default -> {}
        }
        invalidate();
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
