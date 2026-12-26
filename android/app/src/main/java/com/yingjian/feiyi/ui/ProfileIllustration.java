package com.yingjian.feiyi.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.util.AttributeSet;
import android.view.View;

import com.yingjian.feiyi.R;
import com.yingjian.feiyi.databinding.PageStudyBinding;

import java.util.Arrays;
import java.util.Random;

/** Tea table and seal impressions for the profile page. */
public final class ProfileIllustration extends View {
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect src = new Rect();
    private final RectF dest = new RectF();
    private final Path steam = new Path();
    private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF leaf = new RectF();
    private boolean visible;
    private int limit = Integer.MAX_VALUE;
    private final float density = getResources().getDisplayMetrics().density;
    private final int paper = getContext().getColor(R.color.study_paper);
    private final Passport.Stamp[] order = Passport.Stamp.values();
    private int earned;
    private Bitmap image;
    private LinearGradient shade;

    public ProfileIllustration(Context context, AttributeSet attrs) {
        super(context,attrs);
    }

    static final class Art {
        final Bitmap scene, seals, pine, grain;
        Art(Resources res) {
            var sampled = new BitmapFactory.Options();
            sampled.inSampleSize = 2;
            scene = BitmapFactory.decodeResource(res,R.drawable.profile_tea);
            seals = BitmapFactory.decodeResource(res,R.drawable.profile_seals,sampled);
            int size = Math.min(seals.getWidth()/4,seals.getHeight()/2);
            int margin = Math.round(size*.05f);
            pine = Bitmap.createBitmap(seals, seals.getWidth()*3/4+margin, seals.getHeight()/2+margin,
                    size-2*margin,size-2*margin);
            // Small repeatable rice paper grain, with occasional longer fibres.
            grain = Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(grain);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            Random r = new Random(70);
            for (int i=0;i<10000;i++) {
                float x=r.nextInt(256),y=r.nextInt(256);
                p.setColor(i%2==0 ? 0x0d835832 : 0x52ffffff);
                if (i<160) c.drawLine(x,y,x+r.nextFloat()*10-5,y+r.nextFloat()*8-4,p);
                else c.drawPoint(x,y,p);
            }
        }

        void apply(PageStudyBinding views) {
            views.studyScene.setImage(scene);
            views.sealShelf.setImage(seals);
            var texture = new BitmapDrawable(views.paper.getResources(),grain);
            texture.setTileModeXY(Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
            views.paper.setBackground(texture);
        }
    }

    private void setImage(Bitmap bitmap) {
        image = bitmap;
        invalidate();
    }

    void stamps(SharedPreferences book) {
        // Reset tie order when the owner changes.
        Passport.Stamp[] stamps = Passport.Stamp.values();
        Arrays.sort(stamps,(a,b)->Long.compare(book.getLong(b.name(),0),book.getLong(a.name(),0)));
        System.arraycopy(stamps,0,order,0,order.length);
        earned = Passport.count(book);
        invalidate();
    }

    // Use the measured space after the navigation bar, labels and biography.
    // Keep a scroll fallback for landscape, large text and small windows.
    static void fitToScreen(PageStudyBinding page) {
        View.OnLayoutChangeListener fit = (v,l,t,r,b,ol,ot,or,ob) -> {
            ProfileIllustration scene = page.studyScene;
            if (page.getRoot().getHeight()==0 || page.body.getHeight()==0) return;
            var params = (android.view.ViewGroup.MarginLayoutParams)page.body.getLayoutParams();
            int available = page.getRoot().getHeight() - page.body.getHeight()
                    - params.topMargin - page.paper.getPaddingBottom();
            int maxHeight = Math.max(Math.round(160*scene.density),available);
            if (scene.limit!=maxHeight) {
                scene.limit=maxHeight;
                scene.post(scene::requestLayout);
            }
        };
        page.getRoot().addOnLayoutChangeListener(fit);
        page.body.addOnLayoutChangeListener(fit);
    }

    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        int w=MeasureSpec.getSize(widthSpec);
        float h = getId()==R.id.study_scene
                ? Math.min(limit,Math.min(300*density,w*.72f))
                : Math.min(80*density,w*.204f);
        setMeasuredDimension(w,resolveSize(Math.max(1,Math.round(h)),heightSpec));
    }

    @Override public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        visible=isVisible;
        if (visible) invalidate();
    }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        if (getId()==R.id.study_scene) {
            int transparent = paper & 0xffffff;
            // The name overlaps the bottom 59dp, even when the illustration is shortened.
            float nameStart = Math.max(.62f, 1f - 59f * density / h);
            shade = new LinearGradient(0,0,0,h,
                    new int[]{0xb5100c08,0x8a100c08,transparent,0xc9000000|transparent,paper},
                    new float[]{0,.18f,nameStart * .68f,nameStart,1},Shader.TileMode.CLAMP);
            light.setShader(new RadialGradient(0,0,1,0x51291907,0x00291907,Shader.TileMode.CLAMP));
        }
    }

    @Override protected void onDraw(Canvas c) {
        int w=getWidth(), h=getHeight();
        brush.setAlpha(255);
        if (getId()==R.id.study_scene) {
            c.drawColor(image==null ? 0xff35271c : paper);
            if (image!=null) {
                float scale=Math.max(w/(float)image.getWidth(),h/(float)image.getHeight());
                float left=(w-image.getWidth()*scale)/2;
                // Anchor the cup in the lower half even when the header shrinks.
                float top=(h-image.getHeight()*scale)*.57f;
                dest.set(left,top,w-left,top+image.getHeight()*scale);
                c.drawBitmap(image,null,dest,brush);
                boolean animate = visible && (android.os.Build.VERSION.SDK_INT<26
                        || android.animation.ValueAnimator.areAnimatorsEnabled());
                if (animate) {
                    double t=(android.os.SystemClock.uptimeMillis()%600000L)*.001;
                    drawShadows(c,w,h,t);
                    drawSteam(c,dest.left+.264f*dest.width(),dest.top+.55f*dest.height(),t);
                    postInvalidateDelayed(50);
                }
            }
            brush.setShader(shade);
            c.drawRect(0,0,w,h,brush);
            brush.setShader(null);
        } else if (image!=null) {
            for (int i=0;i<4;i++) {
                int cell=order[i].ordinal();
                int col=cell%4,row=cell/4;
                src.set(col*image.getWidth()/4,row*image.getHeight()/2,
                        (col+1)*image.getWidth()/4,(row+1)*image.getHeight()/2);
                float left=(w-h*4)/8f+i*w/4f;
                dest.set(left,0,left+h,h);
                brush.setAlpha(i<earned ? 255 : 54);
                c.drawBitmap(image,src,dest,brush);
            }
        }
    }

    private void drawShadows(Canvas canvas,int width,int height,double t) {
        leaf.set(-1,-1,1,1);
        for (int i=0;i<12;i++) {
            float sway=(float)Math.sin(t*1.15+i*.6);
            canvas.save();
            canvas.translate(width*((i*37%101)/100f+.035f*sway),
                    height*(.51f+.057f*(i%6)) + 5*density*sway);
            canvas.rotate(-38+13*sway+20*(i%3));
            canvas.scale(width*.124f,height*.058f);
            canvas.drawOval(leaf,light);
            canvas.restore();
        }
    }

    private void drawSteam(Canvas c,float x,float y,double t) {
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeCap(Paint.Cap.ROUND);
        for(int i=0;i<3;i++) {
            float phase=(float)((t*.28+i/3.0)%1);
            float a=x+(i-1)*6*density;
            float b=y-35*density*phase;
            float drift=(float)Math.sin(t*1.6+i)*7*density;
            steam.rewind();
            steam.moveTo(a,b);
            steam.cubicTo(a+drift,b-10*density,a-8*density-drift,b-19*density,
                    a+drift*1.4f,b-33*density);
            for (int k=0;k<3;k++) {
                brush.setColor(0xfffff5d7);
                brush.setAlpha((int)((10+7*k)*Math.sin(phase*Math.PI)));
                brush.setStrokeWidth((7-2.8f*k)*(1+phase*.4f)*density);
                c.drawPath(steam,brush);
            }
        }
        brush.setColor(0xffffffff);
        brush.setStyle(Paint.Style.FILL);
    }
}
