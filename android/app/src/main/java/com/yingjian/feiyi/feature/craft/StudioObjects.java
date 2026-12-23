package com.yingjian.feiyi.feature.craft;

import android.content.res.Resources;
import android.graphics.*;
import com.yingjian.feiyi.R;
import java.lang.ref.WeakReference;

/** Two 1254px transparent atlases. Each view owns its own paint and transformations.
 * The actual bitmaps are shared by the courtyard, workshop and gallery. */
final class StudioObjects {
    private static final Rect RING=new Rect(21,4,598,573);
    private static final Rect PLUM=new Rect(637,0,1254,568);
    private static final Rect LEAVES=new Rect(0,590,632,1245);
    private static final Rect KNOT=new Rect(847,578,1032,1254);
    private static final Rect SHAFT=new Rect(4,147,1250,231);
    private static final Rect BAMBOO=new Rect(4,438,1251,504);
    private static final Rect BROCADE=new Rect(23,680,1231,875);
    private static final Rect TOP_BLADE=new Rect(203,1039,625,1083);
    private static final Rect LOWER_BLADE=new Rect(203,1082,625,1118);
    private static final Rect TOP_GRIP=new Rect(623,962,1034,1085);
    private static final Rect LOWER_GRIP=new Rect(623,1084,1034,1208);
    private static final Rect RIVET=new Rect(596,1052,644,1101);
    private static WeakReference<Bitmap> greenery=new WeakReference<>(null), hardware=new WeakReference<>(null);
    private final Resources res;
    private Bitmap boughs, fittings;
    private final RectF dst=new RectF();
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final ColorFilter silhouette=new PorterDuffColorFilter(0xff180f10,PorterDuff.Mode.SRC_IN);
    StudioObjects(Resources r){res=r;}
    private static synchronized Bitmap load(Resources r,boolean wood){
        Bitmap bmp=(wood?hardware:greenery).get();
        if(bmp==null){
            bmp=BitmapFactory.decodeResource(r,wood?R.drawable.craft_fittings:R.drawable.craft_boughs);
            if(wood)hardware=new WeakReference<>(bmp);
            else greenery=new WeakReference<>(bmp);
        }
        return bmp;
    }
    private Bitmap garden(){
        if(boughs==null)boughs=load(res,false);
        return boughs;
    }
    private Bitmap tools(){
        if(fittings==null)fittings=load(res,true);
        return fittings;
    }
    private void sprite(Canvas c,Bitmap src,Rect part,float l,float t,float r,float b,int alpha){
        dst.set(l,t,r,b);
        p.setAlpha(alpha);
        c.drawBitmap(src,part,dst,p);
    }

    void ring(Canvas c,float radius){
        sprite(c,garden(),RING,-radius,-radius,radius,radius,255);
    }
    void branch(Canvas c,boolean plum,float x,float y,float size,float degrees,int alpha,boolean shadow){
        if(alpha<=0)return;
        c.save();c.translate(x,y);c.rotate(degrees);
        if(shadow)p.setColorFilter(silhouette);
        if(plum)sprite(c,garden(),PLUM,-size,0,0,size*.92f,alpha);
        else sprite(c,garden(),LEAVES,0,0,size,size*1.04f,alpha);
        p.setColorFilter(null);
        c.restore();
    }
    void pendant(Canvas c,float x,float y,float h,float tilt){
        c.save();c.translate(x,y);c.rotate(tilt);
        sprite(c,garden(),KNOT,-h*.136f,0,h*.136f,h,255);
        c.restore();
    }
    void rail(Canvas c,boolean bamboo,float midX,float y,float width,int alpha){
        float r=width*(bamboo?.024f:.032f);
        Rect part=bamboo?BAMBOO:SHAFT;
        p.setColorFilter(silhouette);
        sprite(c,tools(),part,midX-width*.49f,y-.46f*r,midX+width*.51f,y+1.63f*r,alpha/2);
        p.setColorFilter(null);
        sprite(c,tools(),part,midX-width*.5f,y-r,midX+width*.5f,y+r,alpha);
    }

    /** Fixed weave pitch. The lower roller clips the fabric, not the pattern scale. */
    void silk(Canvas c,float left,float top,float right,float bottom){
        float width=right-left, step=width*.161f;
        c.save();c.clipRect(left,top,right,bottom);
        for(float y=top;y<bottom;y+=step)
            sprite(c,tools(),BROCADE,left,y,right,y+step+.3f,255);
        c.restore();
    }

    void scissors(Canvas c,float x,float y,float angle,float travel,float time){
        c.save();c.translate(x,y);c.rotate(angle);
        float gap=1.5f+13f*(.5f+.5f*(float)Math.sin(travel*65+time*7));
        c.scale(-.000373f,.000373f);c.translate(404,0);
        for(int pass=0;pass<2;pass++){
            int a=pass==0?103:255;
            c.save();
            if(pass==0){p.setColorFilter(silhouette);c.translate(-13,19);}
            for(int i=-1;i<=1;i+=2){
                c.save();c.rotate(i*gap);
                // Opposite blade and grip are physically one rigid piece.
                if(i>0){
                    sprite(c,tools(),TOP_BLADE,-417,-43,5,1,a);
                    sprite(c,tools(),LOWER_GRIP,3,2,414,126,a);
                }else{
                    sprite(c,tools(),LOWER_BLADE,-417,0,5,36,a);
                    sprite(c,tools(),TOP_GRIP,3,-120,414,3,a);
                }
                c.restore();
            }
            sprite(c,tools(),RIVET,-24,-24,24,25,a);
            p.setColorFilter(null);c.restore();
        }
        c.restore();
    }
}
