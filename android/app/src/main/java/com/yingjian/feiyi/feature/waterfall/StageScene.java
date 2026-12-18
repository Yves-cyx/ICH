package com.yingjian.feiyi.feature.waterfall;

import android.content.res.AssetManager;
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
import java.io.IOException;
import java.io.InputStream;

import static com.yingjian.feiyi.feature.waterfall.CurtainStory.Act;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.Finger;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.unit;
import static com.yingjian.feiyi.feature.waterfall.PuppetRig.*;

/** Independent drawing state for the UI and off-screen encoder. No views or camera frames. */
final class StageScene {
    private static final RectF SCENE = new RectF(0,0,1860,846);
    private final Bitmap mountain;
    private Bitmap backdrop;
    private final MonkeyPuppet monkey;
    private final Controls illustration=new Controls();
    private final Shader studyShade=new LinearGradient(0,0,1860,0,
            new int[]{0xeb1c100c,0xe629160e,0x7325140b,0x9925140b},
            new float[]{0,.39f,.62f,1},Shader.TileMode.CLAMP);
    private final Shader silk=new RadialGradient(0,0,340,
            new int[]{0xffffedb0,0xffffd38d,0xffeda755},
            new float[]{0,.68f,1},Shader.TileMode.CLAMP);
    private final Shader lamp=new RadialGradient(0,-84,304,
            new int[]{0x89ffca62,0x30ffd284,0x00ffd284},
            new float[]{0,.55f,1},Shader.TileMode.CLAMP);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path water = new Path();
    private final Paint verse = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final CurtainCall.Role[] TROOP=CurtainCall.Role.values();
    private final CurtainCall.Follower follower=new CurtainCall.Follower();
    private final Shader shades = new LinearGradient(0,0,0,846,
            new int[]{0x99110d12,0,0,0xd4121017,0xfa120f16},
            new float[]{0,.21f,.74f,.91f,1},Shader.TileMode.CLAMP);
    private final Shader stream = new LinearGradient(0,0,0,655,
            new int[]{0xd725565b,0xff548889,0xf69dcac2,0xf1fcf5cd},null,Shader.TileMode.CLAMP);
    private final Shader dawn=new RadialGradient(1260,300,290,
            new int[]{0xafffe09a,0x66ffc257,0x00ffaf50},null,Shader.TileMode.CLAMP);

    StageScene(AssetManager assets) {
        monkey=new MonkeyPuppet(assets);
        try (InputStream in=assets.open("waterfall/mountain.png")) {
            mountain=BitmapFactory.decodeStream(in);
        } catch(IOException e) { throw new IllegalStateException(e); }
        verse.setTypeface(Typeface.create(Typeface.SERIF,Typeface.BOLD));
        verse.setTextAlign(Paint.Align.CENTER);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    // Only the off-screen canvas has a fixed size for its full lifetime.
    // Use the exact same transform and sampling as a normal frame, once.
    void prepareMovie(int width,int height) {
        backdrop=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        Canvas scaled=new Canvas(backdrop);
        scaled.scale(width/1860f,height/846f);
        scaled.drawBitmap(mountain,null,SCENE,p);
    }

    void replay(Canvas c,int width,int height,StageRecording.Playback replay) {
        draw(c,width,height,replay.time,replay.act,replay.pose,replay.water,null,null,0,0);
    }

    void draw(Canvas c,int width,int height,float t,Act act,Controls controls,CurtainFlow flow,
              CurtainStory story,ShadowLesson lesson,float lessonAge,float density) {
        boolean interactive=story!=null && act!=Act.FINALE;
        if (backdrop!=null) c.drawBitmap(backdrop,0,0,null);
        c.save();
        c.scale(width/1860f,height/846f);
        p.setColor(0xffffffff);
        p.setStyle(Paint.Style.FILL);
        if (backdrop==null) c.drawBitmap(mountain,null,SCENE,p);
        drawWater(c,t,flow);
        if(interactive && act==Act.EXPLORE) drawLight(c,t,story.progress);
        if (lesson==null) drawActors(c,t,act,controls);
        else drawLesson(c,lessonAge,lesson,story.callingSide,width,height,density);
        if(interactive) {
            spotlight(c,story,story.left,story.engaged(-1));
            spotlight(c,story,story.right,story.engaged(1));
        }
        p.setAlpha(255);
        p.setShader(shades);
        c.drawRect(SCENE,p);
        p.setShader(null);
        if (interactive) {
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
    }

    private void drawWater(Canvas c,float t,CurtainFlow flow) {
        float opening=flow.opening;
        float focus=flow.focus;
        float pull=flow.spray*opening;
        if (opening>0) {
            p.setStyle(Paint.Style.FILL);
            p.setShader(dawn);
            p.setAlpha((int)(opening*(72+165*flow.burst)));
            c.drawRect(965,0,1555,622,p);
            p.setShader(null);
            p.setAlpha(255);
        }
        // Two sheets diverge from the lip. Flow lines stay inside each sheet.
        for(int sign=-1;sign<=1;sign+=2) {
            c.save();
            c.translate(1260,0);
            c.scale(sign,1);
            float gap=opening*205;
            water.rewind();
            water.moveTo(-2,0);
            float rim=gap-2+20*pull;
            water.cubicTo(-2,focus*.42f,rim-4,focus*.46f,rim,focus);
            water.quadTo(rim,focus+(650-focus)*.45f,gap-2+18*opening,650);
            water.lineTo(242+gap*.26f,650);
            water.cubicTo(238+gap*.26f,474,188+gap*.4f,212,216,0);
            water.close();
            c.clipPath(water);
            p.setAlpha(255);
            p.setShader(stream);
            p.setStyle(Paint.Style.FILL);
            c.drawRect(-3,0,344,655,p);
            p.setShader(null);
            if (opening>0) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(6+10*pull);
                p.setColor(0xfffff4b9);
                p.setAlpha((int)(85*opening+145*pull));
                c.drawPath(water,p);
            }
            p.setStyle(Paint.Style.STROKE);
            for(int i=0;i<82;i++) {
                float x=i*4.1f;
                float shift=3*(float)Math.sin(t*1.8+i);
                p.setColor(i%4==0 ? 0x35ffe8b7 : 0x2071a7aa);
                p.setStrokeWidth(i%4==0?1.8f:6f);
                water.rewind();
                water.moveTo(x,0);
                water.cubicTo(x-19,183,x+shift+pull*68,focus+70,x+14+shift,662);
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
            if (pull>.01f || flow.burst>0) {
                for(int i=0;i<24;i++) {
                    boolean splash=i>=12;
                    float f=splash ? 1-flow.burst : (t*1.6f+i*.381f)%1;
                    float power=splash ? flow.burst : pull*(1-f);
                    if (power<.01f) continue;
                    float x=1260+sign*(gap+f*(42+9*(i%9)));
                    float y=(splash?640:focus)-f*(82+24*(i%7))+216*f*f;
                    p.setColor(0xfff9ffdf);
                    p.setAlpha((int)(218*power));
                    c.drawCircle(x,y,1.5f+(i%4)*power,p);
                }
            }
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

    private void drawLesson(Canvas c,float age,ShadowLesson lesson,int side,int width,int height,
                            float density) {
        p.setStyle(Paint.Style.FILL);
        p.setAlpha(255);
        p.setShader(studyShade);
        c.drawRect(SCENE,p);
        p.setShader(null);
        c.save();
        // Undo the stage's aspect stretch for the round screen. Keep it below the toolbar.
        float sx=width/SCENE.width(), sy=height/SCENE.height();
        float top=62*density/sy;
        float radius=Math.min((764-top)*.5f,380*sx/sy);
        c.translate(1310,(top+764)*.5f);
        c.scale(radius*sy/(340*sx),radius/340);
        float light=lesson==ShadowLesson.LIGHT ? .5f-.5f*(float)Math.cos(age*1.6) : 1;
        p.setColor(0xff68361c);
        c.drawCircle(0,0,331,p);
        p.setShader(silk);
        p.setAlpha((int)(69+181*light));
        c.drawCircle(0,0,331,p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);
        p.setColor(0xeaffd386);
        c.drawCircle(0,0,340,p);
        p.setColor(0x8369371a);
        c.drawCircle(0,0,323,p);
        p.setStyle(Paint.Style.FILL);
        c.translate(0,80);
        c.scale(1.34f,1.34f);
        monkey.illustrate(c,illustration,lesson,age,side,light);
        c.restore();
    }

    private void drawActors(Canvas c,float t,Act act,Controls controls) {
        float scale=controls.feet.scale;
        float age=controls.actAge;
        c.save();
        c.translate(controls.bodyX,controls.hipY());
        c.scale(scale,scale);
        p.setStyle(Paint.Style.FILL);
        p.setAlpha(255);
        p.setShader(lamp);
        c.drawRect(-305,-389,305,221,p);
        p.setShader(null);
        c.restore();

        if (act==Act.FINALE) {
            for (CurtainCall.Role role : TROOP) {
                if (!follower.pose(role,age)) continue;
                float s=follower.size;
                float y=follower.floor-follower.lift-(SOLE-follower.bend)*s;
                float shade=1-unit(follower.lift/140);
                float width=(56+36*shade)*s;
                p.setColor(0x62321912);
                p.setAlpha((int)(98*shade));
                c.drawOval(follower.x-width,follower.floor-4,
                        follower.x+width,follower.floor+3,p);
                c.save();
                c.translate(follower.x,y);
                c.scale(follower.faceLeft ? -s : s,s);
                monkey.follower(c,age+role.ordinal(),role,follower);
                c.restore();
            }
            drawVerse(c,age);
        }
        c.save();
        c.translate(controls.bodyX,controls.hipY());
        c.scale(scale,scale);
        p.setColor(0x66321912);
        c.drawOval(-90,SOLE-controls.drop-5,92,SOLE-controls.drop+6,p);
        monkey.draw(c,t,controls);
        c.restore();
    }

    private void drawVerse(Canvas c,float age) {
        if (age<CurtainCall.COUPLET) return;
        c.save();
        c.translate(610,211);
        verse.setTextSize(61);
        verse.setColor(0xff4a241d);
        String couplet="花果山福地水帘洞洞天";
        for (int i=0;i<10;i++) {
            float reveal=CurtainCall.ease((age-CurtainCall.COUPLET-i*.103f)/.28f);
            if (reveal<=0) break;
            verse.setAlpha((int)(250*reveal));
            c.drawText(couplet,i,i+1,i<5?54:-39,54+(i%5)*70+14*(1-reveal),verse);
        }
        float stamp=CurtainCall.ease((age-CurtainCall.SEAL)/.16f);
        if (stamp>0) {
            c.translate(-107,284);
            float scale=1+.38f*(1-stamp)-.06f*CurtainCall.beat(age-CurtainCall.SEAL,.14f,.21f,.32f);
            c.scale(scale,scale);
            c.rotate(-3);
            verse.setColor(0xffa32c17);
            verse.setAlpha((int)(232*stamp));
            c.drawRoundRect(-21,-49,21,48,6,6,verse);
            verse.setTextSize(23);
            verse.setColor(0xffffdc95);
            verse.setAlpha((int)(255*stamp));
            c.drawText("美",0,-21,verse);
            c.drawText("猴",0,7,verse);
            c.drawText("王",0,35,verse);
        }
        c.restore();
    }

    private void drawLight(Canvas c,float t,float progress) {
        float pulse=(float)Math.sin(t*3);
        p.setColor(0x55fff2a0);
        c.drawCircle(LIGHT_PX,LIGHT_PY,48+pulse*6+progress*30,p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4);
        p.setColor(0xffffefac);
        c.drawCircle(LIGHT_PX,LIGHT_PY,32+pulse*4,p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xffffbe39);
        c.drawCircle(LIGHT_PX,LIGHT_PY,13,p);
    }

    private void spotlight(Canvas c,CurtainStory story,Finger finger,boolean active) {
        if(finger==null || (story.act==Act.EXPLORE && CurtainStory.atFalls(finger))) return;
        float x=finger.x()*1860,y=finger.y()*846;
        p.setColor(0x80182e2c);
        c.drawCircle(x,y,17,p);
        if (active && story.progress>0) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(4);
            p.setColor(0xffffcb55);
            c.drawArc(x-24,y-24,x+24,y+24,-90,360*story.progress,false,p);
            p.setStyle(Paint.Style.FILL);
        }
        p.setColor(active || finger.extended()?0xffffd466:0xfff9f2d0);
        c.drawCircle(x,y,10,p);
    }
}
