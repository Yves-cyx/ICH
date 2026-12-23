package com.yingjian.feiyi.feature.craft;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;
import com.yingjian.feiyi.R;

public final class WorkshopBannerView extends View {
    private final WorkshopAtmosphere atmosphere;
    private final WorkshopAtmosphere.Scene scene;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Path flower = new Path();
    private final Bitmap textile;
    private static final int GRID = 16;
    private final float[] mesh = new float[(GRID+1)*(GRID+1)*2];
    private final int[] shade = new int[mesh.length/2];
    private Shader fade;

    public WorkshopBannerView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        scene = "type".equals(getTag()) ? WorkshopAtmosphere.Scene.TYPE :
                "dye".equals(getTag()) ? WorkshopAtmosphere.Scene.DYE : WorkshopAtmosphere.Scene.PAPER;
        int resource = switch (scene) {
            case DYE -> R.drawable.craft_courtyard;
            case PAPER -> R.drawable.craft_plum;
            case TYPE -> R.drawable.craft_study;
        };
        atmosphere = new WorkshopAtmosphere(context, resource, scene);
        textile = scene == WorkshopAtmosphere.Scene.DYE
                ? BitmapFactory.decodeResource(getResources(),R.drawable.craft_dye_photo) : null;
        if (scene == WorkshopAtmosphere.Scene.PAPER) {
            PaperCutDocument document = new PaperCutDocument();
            PaperCutPattern.LOTUS.cutSample(document);
            flower.set(document.opened());
        }
        paint.setTypeface(Typeface.create("serif",Typeface.BOLD));
        paint.setTextAlign(Paint.Align.CENTER);
    }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        int color = scene.ground & 0xffffff;
        fade = new LinearGradient(0,0,Math.max(1,w),0,new int[]{
                0xf4000000|color,0xd0000000|color,0x12000000|color,color},
                new float[]{0,.36f,.73f,1},Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w==0 || h==0) return;
        atmosphere.draw(canvas, this, .44f);
        float t = atmosphere.time();
        canvas.save();
        canvas.translate(.766f*w,.5f*h);
        float radius = Math.min(.181f*w,.368f*h);
        canvas.scale(radius,radius);
        if (scene == WorkshopAtmosphere.Scene.PAPER) {
            canvas.translate(0,.06f*(float)Math.sin(t*2.7f));
            canvas.rotate(-12+7*(float)Math.sin(t*1.82f));
            canvas.skew(.1f*(float)Math.sin(t*2),0);
            canvas.translate(.09f,.12f);
            paint.setColor(0x631e0a03);
            canvas.drawPath(flower,paint);
            canvas.translate(-.09f,-.12f);
            paint.setColor(0xffbd1b0b);
            canvas.drawPath(flower,paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(.011f);
            paint.setColor(0xffffb673);
            canvas.drawPath(flower,paint);
            paint.setStyle(Paint.Style.FILL);
        } else if (textile != null) {
            canvas.rotate(-9);
            for (int i=0;i<shade.length;i++) {
                float x = (i%(GRID+1))/(float)GRID, y = (i/(GRID+1))/(float)GRID;
                float ripple = (float)Math.sin(x*10 - t*3.6 + 2*y);
                mesh[i*2] = -1+2*x+y*(.18f*(float)Math.sin(t*2.5-y)+.047f*ripple);
                mesh[i*2+1] = -1+2*y+.13f*ripple*(.3f+y);
                int value = (int)(220 + 35*ripple);
                shade[i] = 0xff000000|value*0x10101;
            }
            canvas.drawBitmapMesh(textile,GRID,GRID,mesh,0,shade,0,paint);
        } else {
            for(int i=0;i<2;i++) {
                canvas.save();
                canvas.translate(i==0 ? .43f : -.46f, (i==0 ? -.28f : .4f)+.058f*(float)Math.sin(t*2.5+i));
                canvas.rotate(i==0 ? 13 : -9);
                canvas.scale(.01f,.01f);
                paint.setColor(0x9a100805);
                canvas.drawRoundRect(-47,-40,66,80,6,6,paint);
                paint.setColor(0xff5f361d);
                canvas.drawRoundRect(-51,-54,51,66,5,5,paint);
                paint.setColor(0xffc7894c);
                canvas.drawRoundRect(-51,-55,51,51,5,5,paint);
                for(int j=0;j<16;j++) {
                    paint.setColor(0x24663914);
                    canvas.drawLine(-51,j*6-49,51,j*6-43,paint);
                }
                paint.setTextSize(80);
                paint.setColor(0xffffd69f);
                canvas.drawText(i==0 ? "山" : "水",0,28,paint);
                paint.setColor(0xff29190c);
                canvas.drawText(i==0 ? "山" : "水",-1,26,paint);
                canvas.restore();
            }
        }
        canvas.restore();
        if (scene!=WorkshopAtmosphere.Scene.TYPE) atmosphere.foreground(canvas,w,h,1);
        paint.setShader(fade);
        paint.setAlpha(255);
        canvas.drawRect(0,0,w,h,paint);
        paint.setShader(null);
    }
}
