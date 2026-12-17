package com.yingjian.feiyi.feature.waterfall;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import java.io.IOException;
import java.io.InputStream;

import static com.yingjian.feiyi.feature.waterfall.PuppetRig.*;

/** Each piece rotates around a hole in the original 1254 px leather sheet. */
final class MonkeyPuppet {
    private final Bitmap sheet, shadow;
    private final Paint lit = hide(1f), far = hide(.76f), troop = hide(.61f);
    private final Paint shade = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint thread = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Arm back = new Arm(-1), front = new Arm(1);
    private final Leg rear = new Leg(-1), forward = new Leg(1);
    private final Rect shadowSrc = new Rect();
    private final int[] offset = new int[2];

    // Source box and pivot, in pixels. Paired joints also specify the second hole.
    private static final Piece HEAD = new Piece(39,0,394,408,199,374);
    private static final Piece COAT = new Piece(463,15,778,412,627,97);
    private static final Piece APRON = new Piece(784,71,1254,394,1072,111);
    private static final Piece SLEEVE = new Piece(88,430,318,788,208,465,192,750);
    private static final Piece FOREARM = new Piece(543,431,660,794,607,474,602,754);
    private static final Piece POINT = new Piece(843,521,1235,709,883,618,1222,550);
    private static final Piece THIGH = new Piece(93,794,322,1254,205,838,202,1214);
    private static final Piece SHIN = new Piece(494,802,652,1172,581,851,555,1148);
    private static final Piece FOOT = new Piece(494,1126,724,1245,555,1148);
    private static final Piece OPEN = new Piece(798,875,1244,1115,845,1021,1229,952);

    MonkeyPuppet(AssetManager assets) {
        try (InputStream in=assets.open("waterfall/monkey.png")) {
            sheet=BitmapFactory.decodeStream(in);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        // Blur only once, in sheet space. Moving parts each cast their own soft shadow.
        sheet.setHasMipMap(true);
        Paint blur=new Paint();
        blur.setMaskFilter(new BlurMaskFilter(8,BlurMaskFilter.Blur.NORMAL));
        shadow=sheet.extractAlpha(blur,offset);
        shade.setColor(0x69230803);
        thread.setStrokeCap(Paint.Cap.ROUND);
    }

    private static Paint hide(float light) {
        Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        paint.setColorFilter(new ColorMatrixColorFilter(new float[]{
                1.25f*light,0,0,0,-29,
                0,1.22f*light,0,0,-30,
                0,0,1.02f*light,0,-18,
                0,0,0,1,0
        }));
        paint.setAlpha(228);
        return paint;
    }

    private static final class Piece {
        final Rect src;
        final RectF aroundPivot;
        final float axis, length;

        Piece(int l,int t,int r,int b,int px,int py) {
            this(l,t,r,b,px,py,px+1,py);
        }

        Piece(int l,int t,int r,int b,int px,int py,int endX,int endY) {
            src=new Rect(l,t,r,b);
            aroundPivot=new RectF(l-px,t-py,r-px,b-py);
            axis=angle(endX-px,endY-py);
            length=(float)Math.hypot(endX-px,endY-py);
        }
    }

    private static float angle(float dx,float dy) {
        return (float)Math.toDegrees(Math.atan2(dy,dx));
    }

    private void part(Canvas c,Piece piece,Paint leather,float x,float y,
                      float degrees,float sx,float sy) {
        c.save();
        c.translate(x,y);
        c.rotate(degrees);
        c.scale(sx,sy);
        shadowSrc.set(piece.src);
        shadowSrc.offset(-offset[0],-offset[1]);
        c.drawBitmap(shadow,shadowSrc,piece.aroundPivot,shade);
        c.drawBitmap(sheet,piece.src,piece.aroundPivot,leather);
        c.restore();
    }

    private void segment(Canvas c,Piece piece,Paint leather,float x,float y,float ex,float ey) {
        float size=(float)Math.hypot(ex-x,ey-y)/piece.length;
        part(c,piece,leather,x,y,angle(ex-x,ey-y)-piece.axis,size,size);
    }

    void draw(Canvas c,float t,Controls pose) {
        back.aim(pose.left.x,pose.left.y,pose.left.turn);
        front.aim(pose.right.x,pose.right.y,pose.right.turn);
        pose.plant(rear);
        pose.plant(forward);
        c.save();
        c.rotate(pose.lean);
        rod(c,back);
        rod(c,front);
        c.restore();
        assemble(c,t,pose.lean,pose.waist,true,pose.left.point,pose.right.point);
    }

    void follower(Canvas c,float t,float stride,float bow) {
        back.aim(-144,-54,0);
        front.aim(177,-195+114*bow,0);
        rear.step(stride);
        forward.step(stride);
        assemble(c,t,0,3*stride,false,false,false);
    }

    private void assemble(Canvas c,float t,float lean,float waist,boolean lead,boolean leftPoint,boolean rightPoint) {
        Paint near=lead?lit:troop;
        Paint behind=lead?far:troop;
        leg(c,rear,behind);
        leg(c,forward,near);
        c.save();
        c.rotate(lean);
        arm(c,back,behind,leftPoint);
        float look=(float)Math.sin(t*2.5)*1.65f+
                Math.max(-14,Math.min(11,(front.endY+128)*.12f));
        part(c,HEAD,near,0,-137,look,.343f,.343f);
        part(c,COAT,near,0,-128,0,.34f,.35f);
        part(c,APRON,near,0,-28,waist-lean,.36f,.257f);
        arm(c,front,near,rightPoint);
        if(lead) {
            knot(c,back.x,back.y);
            knot(c,front.x,front.y);
            knot(c,0,-28);
        }
        c.restore();
    }

    private void leg(Canvas c,Leg leg,Paint paint) {
        segment(c,SHIN,paint,leg.midX,leg.midY,leg.endX,leg.endY);
        part(c,FOOT,paint,leg.endX,leg.endY,0,.217f,.217f);
        segment(c,THIGH,paint,leg.x,leg.y,leg.midX,leg.midY);
        knot(c,leg.midX,leg.midY);
    }

    private void arm(Canvas c,Arm a,Paint paint,boolean point) {
        segment(c,FOREARM,paint,a.midX,a.midY,a.endX,a.endY);
        segment(c,SLEEVE,paint,a.x,a.y,a.midX,a.midY);
        Piece hand=point?POINT:OPEN;
        float size=HAND/hand.length;
        c.save();
        c.translate(a.endX,a.endY);
        c.scale(a.side,1);
        part(c,hand,paint,0,0,(float)Math.toDegrees(a.handAngle)-hand.axis,size,size);
        c.restore();
        knot(c,a.midX,a.midY);
        knot(c,a.endX,a.endY);
    }

    private void knot(Canvas c,float x,float y) {
        thread.setColor(0xea381709);
        c.drawCircle(x,y,3.2f,thread);
        thread.setColor(0xffdfa759);
        c.drawCircle(x-.3f,y-.7f,1.3f,thread);
    }

    private void rod(Canvas c,Arm arm) {
        thread.setStrokeWidth(2.1f);
        thread.setColor(0x90431e0d);
        c.drawLine(arm.endX,arm.endY,arm.endX+arm.side*102,420,thread);
    }
}
