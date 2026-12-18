package com.yingjian.feiyi.feature.waterfall;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;

import java.io.IOException;
import java.io.InputStream;

import static com.yingjian.feiyi.feature.waterfall.PuppetRig.*;

/** Each piece rotates around a hole in the original 1254 px leather sheet. */
final class MonkeyPuppet {
    private final Bitmap sheet, shadow;
    private final Paint lit = hide(1f), far = hide(.76f);
    private final Paint scout=hide(.74f,.65f,.60f), leaper=hide(.56f,.75f,.78f);
    private final Paint lookout=hide(.78f,.77f,.60f), straggler=hide(.74f,.55f,.55f);
    private final Path tail=new Path();
    private final Paint shade = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint thread = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint[] lantern=new Paint[21];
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
        tail.moveTo(-22,-9);
        tail.cubicTo(-86,49,-162,33,-156,-40);
        tail.cubicTo(-151,-94,-92,-81,-105,-47);
        tail.cubicTo(-110,-32,-129,-34,-128,-47);
    }

    private static Paint hide(float light) {
        return hide(light,light,light);
    }

    private static Paint hide(float red,float green,float blue) {
        Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        paint.setColorFilter(new ColorMatrixColorFilter(new float[]{
                1.25f*red,0,0,0,-29,
                0,1.22f*green,0,0,-30,
                0,0,1.02f*blue,0,-18,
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
        aim(pose);
        c.save();
        c.rotate(pose.lean);
        rod(c,back);
        rod(c,front);
        c.restore();
        assemble(c,t,pose,null,lit);
    }

    private void aim(Controls pose) {
        back.aim(pose.left.x,pose.left.y,pose.left.turn);
        front.aim(pose.right.x,pose.right.y,pose.right.turn);
        pose.plant(rear);
        pose.plant(forward);
    }

    void illustrate(Canvas c,Controls pose,ShadowLesson lesson,float age,int side,float brightness) {
        lesson.pose(pose,side,age);
        aim(pose);
        Paint leather=lit;
        if (lesson==ShadowLesson.RODS) {
            thread.setColor(0xdd512b13);
            thread.setStrokeWidth(3.3f);
            c.drawLine(0,-121,-18,420,thread);
            for (int sign=-1;sign<=1;sign+=2) {
                Arm arm=sign<0 ? back : front;
                thread.setStrokeWidth(sign==side ? 4.3f : 2.8f);
                thread.setColor(sign==side ? 0xff9c3017 : 0xcc512b13);
                c.drawLine(arm.endX,arm.endY,sign*234,258,thread);
            }
        } else if (lesson==ShadowLesson.LIGHT) {
            int i=Math.round(brightness*(lantern.length-1));
            if (lantern[i]==null) lantern[i]=hide(.17f+.94f*i/(lantern.length-1));
            leather=lantern[i];
        }
        assemble(c,age,pose,null,leather);
        if (lesson==ShadowLesson.RODS) {
            Arm arm=side<0 ? back : front;
            mark(c,arm.endX,arm.endY);
        } else if (lesson==ShadowLesson.JOINTS) {
            mark(c,back.midX,back.midY);
            mark(c,front.midX,front.midY);
        }
    }

    private void mark(Canvas c,float x,float y) {
        thread.setStyle(Paint.Style.STROKE);
        thread.setColor(0xff8f2d13);
        thread.setStrokeWidth(4);
        c.drawCircle(x,y,11,thread);
        thread.setColor(0xffffe69e);
        thread.setStrokeWidth(1.7f);
        c.drawCircle(x,y,11,thread);
        thread.setStyle(Paint.Style.FILL);
        knot(c,x,y);
    }

    void follower(Canvas c,float t,CurtainCall.Role role,CurtainCall.Follower pose) {
        Paint leather=switch(role) {
            case SCOUT -> scout;
            case LEAPER -> leaper;
            case LOOKOUT -> lookout;
            case STRAGGLER -> straggler;
        };
        back.aim(pose.backX,pose.backY,0);
        front.aim(pose.frontX,pose.frontY,pose.frontTurn);
        rear.step(pose.stride,pose.bend);
        forward.step(pose.stride,pose.bend);
        c.save();
        c.rotate(pose.tail,-22,-9);
        thread.setStyle(Paint.Style.STROKE);
        thread.setColor(0xe3431c0c);
        thread.setStrokeWidth(14);
        c.drawPath(tail,thread);
        thread.setColor(0xe1b66525);
        thread.setStrokeWidth(5);
        c.drawPath(tail,thread);
        thread.setStyle(Paint.Style.FILL);
        c.restore();
        assemble(c,t,null,pose,leather);
    }

    private void assemble(Canvas c,float t,Controls hero,CurtainCall.Follower follower,Paint near) {
        boolean lead=hero!=null;
        float lean=lead ? hero.lean : follower.lean;
        float waist=lead ? hero.waist : follower.lean*.3f+3*follower.stride;
        boolean reverse=lead ? hero.lookingBack : follower.glance;
        Paint behind=lead && near==lit ? far : near;
        leg(c,rear,behind);
        leg(c,forward,near);
        c.save();
        c.rotate(lean);
        arm(c,back,behind,lead && hero.left.point);
        float look=(float)Math.sin(t*2.5)*1.65f;
        if (lead) {
            float wrist=reverse ? back.endY : front.endY;
            look+=hero.headPitch+Math.max(-13,Math.min(11,(wrist+128)*.11f));
        } else look+=follower.head;
        // Turn the separate head around its brass neck pin. The arms keep their screen sides.
        part(c,HEAD,near,0,-137,reverse ? -look : look,reverse ? -.343f : .343f,.343f);
        part(c,COAT,near,0,-128,0,.34f,.35f);
        part(c,APRON,near,0,-28,waist-lean,.36f,.257f);
        arm(c,front,near,lead && hero.right.point);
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
