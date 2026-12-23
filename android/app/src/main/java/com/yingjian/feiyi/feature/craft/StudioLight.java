package com.yingjian.feiyi.feature.craft;

import android.graphics.*;
import android.view.View;

/** Local lights live in display space. Exporting the raw artwork bypasses them. */
final class StudioLight {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Shader shaft = new LinearGradient(-1,0,1,0,
            new int[]{0x00ffefbd,0x99fff0c6,0x00ffefbd},null,Shader.TileMode.CLAMP);
    private final Shader rim = new RadialGradient(0,0,1,
            new int[]{0x00130502,0x00130502,0x93130502},new float[]{0,.4f,1},Shader.TileMode.CLAMP);
    private final Shader sun = new RadialGradient(0,0,1,0xfffff4cf,0x00ffc371,Shader.TileMode.CLAMP);
    private float previous;
    private boolean hidden;

    void reveal(Canvas c, View scene, float progress, float time) {
        float w=scene.getWidth(),h=scene.getHeight();
        boolean cover = progress>.035f && progress<.91f;
        if (hidden!=cover && scene.getParent() instanceof WorkshopStage stage) {
            hidden=cover;
            View dock=stage.getChildAt(stage.getChildCount()-1);
            dock.animate().alpha(cover?.09f:1).translationY(cover?dock.getHeight()*.66f:0)
                    .setDuration(cover?150:340).start();
        }
        float before=previous;
        previous=progress;
        if (progress<=0 || progress>=1) return;
        float pulse=(float)Math.sin(progress*Math.PI);
        c.save();
        c.translate(w*.5f,h*.5f);
        c.scale(w*.74f,h*.77f);
        paint.setShader(rim);
        paint.setAlpha((int)(228*pulse));
        c.drawRect(-1,-1,1,1,paint);
        c.restore();
        float glow=CraftMotion.ease((progress-.14f)/.5f)*(1-CraftMotion.ease((progress-.66f)/.34f));
        float posX=w*(.04f+.82f*progress);
        c.save();
        c.translate(posX,-h*.025f);
        c.scale(w*.72f,w*.69f);
        paint.setShader(sun);
        paint.setAlpha((int)(185*glow));
        c.drawRect(-1,-1,1,1,paint);
        c.restore();
        paint.setShader(shaft);
        for (int j=0;j<5;j++) {
            c.save();
            c.translate(posX,-h*.06f);
            c.rotate(21-j*8+9*(float)Math.sin(j*3+time*.83f));
            c.scale(w*(j%2==0?.072f:.19f),1);
            paint.setAlpha((int)(glow*(j%2==0?68:48)));
            c.drawRect(-1,0,1,h*1.4f,paint);
            c.restore();
        }
        paint.setShader(null);
        if (before>progress) return;
        for (int i=0;i<32;i++) {
            float t=(i*.618f+progress*.48f)%1;
            float x=w*(i*.387f%1+.032f*(float)Math.sin(8*t+i));
            float y=h*(1-t);
            paint.setColor(((int)(glow*190*Math.sin(Math.PI*t))<<24)|0xffecc4);
            c.drawCircle(x,y,w*(.0014f+.0007f*(i%4)),paint);
        }
    }

    void chips(Canvas c, float x, float y, float angle, float size, float time) {
        c.save();
        c.translate(x,y);
        c.rotate(angle);
        for(int i=0;i<8;i++){
            float t=(i*.314f+time*2.3f)%1;
            float dx=-size*t*(.062f+.017f*(i%4));
            float dy=(i%2==0?1:-1)*size*t*(.022f+.008f*(i%3));
            float r=size*(.0025f+.001f*(i%3));
            paint.setColor(((int)(216*(1-t))<<24)|(i%3==0?0xff9a52:0xbe2314));
            c.save();
            c.rotate(i*19+570*t,dx,dy);
            c.drawOval(dx-r*1.8f,dy-r,dx+r,dy+r,paint);
            c.restore();
        }
        c.restore();
    }
}
