package com.yingjian.feiyi.feature.craft;

import android.graphics.*;
import android.os.SystemClock;

/** Pendulums and loose petals in the same 1536 x 1024 space as the veranda. */
final class Veranda {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path petal=new Path();
    private final Shader brass=new LinearGradient(-24,0,24,0,
            new int[]{0xff371904,0xffae651d,0xffffde86,0xffad6222,0xff371704},null,Shader.TileMode.CLAMP);
    private final Shader silk=new RadialGradient(-5,-6,47,
            new int[]{0xffffebb0,0xfffeaa42,0xffbd2e13,0xff6c120b},null,Shader.TileMode.CLAMP);
    private final Shader flare=new RadialGradient(0,0,1,
            new int[]{0xb4ffe4a1,0x62ff8920,0x00ff7721},null,Shader.TileMode.CLAMP);
    private final float[] angle=new float[3],speed=new float[3],tail=new float[3];
    private final float[] x=new float[28],y=new float[28],vx=new float[28],vy=new float[28];
    private float previousX,previousY,previousCamera=780;
    private long lastFrame;
    private boolean touching;
    Veranda(){
        petal.moveTo(-9,0);
        petal.cubicTo(-3,-4,5,-9,9,-1);
        petal.quadTo(6,-1,9,2);
        petal.quadTo(2,9,-9,0);
        for(int i=0;i<x.length;i++){x[i]=(i*257+37)%1536;y[i]=(i*145+56)%1024;}
    }
    void touch(float px,float py,boolean start,boolean end){
        if(start){previousX=px;previousY=py;touching=true;}
        if(!touching)return;
        float dx=px-previousX,dy=py-previousY;
        for(int i=0;i<x.length;i++){
            float rx=x[i]-px,ry=y[i]-py;
            float a=Math.max(0,1-(rx*rx+ry*ry)/67000);
            vx[i]=limit(vx[i]+a*(dx*5+rx*.56f),600);
            vy[i]=limit(vy[i]+a*(dy*5+ry*.56f-22),450);
        }
        previousX=px;previousY=py;touching=!end;
    }
    private static float limit(float v,float n){return Math.max(-n,Math.min(n,v));}
    private static float wave(float x){return (float)Math.sin(x);}
    void draw(Canvas c,float t,float center){
        long now=SystemClock.uptimeMillis();
        float dt=Math.min(.05f,(now-lastFrame)*.001f);
        lastFrame=now;
        float delta=center-previousCamera;
        previousCamera=center;
        for(int i=0;i<3;i++){
            speed[i]+=dt*(31*wave(t*2.1f+i*2)-16*angle[i]-2.3f*speed[i]) + limit(delta*.088f,9);
            angle[i]=limit(angle[i]+dt*speed[i],18);
            tail[i]+=(limit(-speed[i]*.39f,19)-tail[i])*Math.min(1,dt*8);
            float pivot=107+512*i+(780-center)*.085f;
            if(Math.abs(pivot-center)<410)lantern(c,pivot,48,angle[i],tail[i],t+i,i==1?1:.79f);
        }
        for(int i=0;i<x.length;i++){
            float phase=t*1.9f+i*2.5f;
            vx[i]*=1-dt*2.7f;vy[i]*=1-dt*2.7f;
            x[i]+=dt*(vx[i]+29*wave(phase)+16)+delta*(i%3+1)*-.062f;
            y[i]+=dt*(vy[i]+55+i%7*9+23*wave(phase*.7f));
            if(y[i]>1042){y[i]=-16;x[i]=(i*383+t*17)%1536;}
            if(x[i]<-20)x[i]+=1576;
            if(x[i]>1556)x[i]-=1576;
            if(Math.abs(x[i]-center)>410)continue;
            c.save();
            c.translate(x[i],y[i]);
            c.rotate(74*phase+vx[i]*.15f);
            float size=.52f+i%5*.19f;
            c.scale(size,size*wave(phase*1.19f));
            p.setColor(i%3==0?0xeffed6ad:0xead4482c);
            c.drawPath(petal,p);
            p.setColor(0xaaffebbc);p.setStrokeWidth(.8f);
            c.drawLine(-8,0,4,-1,p);
            c.restore();
        }
    }

    private void lantern(Canvas c,float x,float y,float theta,float bend,float t,float scale){
        c.save();
        c.translate(x,y);c.scale(scale,scale);c.rotate(theta);
        p.setColor(0xff472411);p.setStrokeWidth(3);c.drawLine(0,0,0,102,p);
        p.setColor(0xffffcd76);p.setStrokeWidth(.8f);c.drawLine(-1,0,-1,102,p);
        c.translate(0,130);
        c.save();
        float glow=104+6*wave(t*4);
        c.scale(glow,glow);p.setShader(flare);p.setAlpha(163);c.drawCircle(0,0,1,p);c.restore();
        p.setShader(silk);p.setAlpha(255);c.drawRoundRect(-33,-42,33,42,30,30,p);
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);
        p.setColor(0x9762210b);
        for(int j=-4;j<=4;j++){
            float k=j/4f;
            float rib=32-6*k*k;
            c.drawArc(-rib,k*32-4,rib,k*32+4,0,180,false,p);
        }
        for(int j=1;j<=3;j++)c.drawOval(-11*j,-42,11*j,42,p);
        p.setStyle(Paint.Style.FILL);p.setShader(brass);
        for(int j=-1;j<=1;j+=2){
            c.drawRoundRect(-20,j*40-4,20,j*40+4,2,2,p);
            c.drawRoundRect(-14,j*46-3,14,j*46+3,2,2,p);
        }
        p.setShader(null);c.translate(0,49);c.rotate(bend+3*wave(t*2));
        p.setColor(0xff982717);p.setStrokeWidth(2);c.drawLine(0,0,0,22,p);
        p.setColor(0xffffc86a);c.drawCircle(0,9,3.6f,p);
        for(int j=-7;j<=7;j++){
            p.setColor(j%4==0?0xfff29b43:0xffba3018);
            c.drawLine(j*.37f,19,j+4*wave(t*4+.12f*j)+bend*.3f,66+j%3,p);
        }
        p.setColor(0xffecb955);c.drawRect(-4,19,4,23,p);c.restore();
    }
}