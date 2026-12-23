package com.yingjian.feiyi.feature.craft;

import android.content.Context;
import com.yingjian.feiyi.R;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** Moving light lives behind the working material and is never included in exports. */
final class WorkshopAtmosphere {
    enum Scene {
        PAPER(0xff2b1b14, 0xffffc075), DYE(0xff112f43, 0xff84dfff), TYPE(0xff302017, 0xffffb878);

        final int ground;
        final int light;

        Scene(int ground, int light) {
            this.ground = ground;
            this.light = light;
        }
    }

    final StudioObjects objects;
    private Bitmap photo;
    private final int imageResource;
    private final Scene scene;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF image = new RectF();
    private final Shader light;
    private final Shader occlusion = new RadialGradient(0,0,1,
            new int[]{0xb7180e0b,0x551b100c,0x001a1210},null,Shader.TileMode.CLAMP);
    private final Shader window = new LinearGradient(0,0,1,0,
            new int[]{0x00ffefbb,0x3bffdf9b,0x36fff3c9,0x0522160d,0x33201007,0x09ffd39a,0x32ffdd99,0x00fff1be},
            new float[]{0,.12f,.43f,.47f,.53f,.59f,.73f,1},Shader.TileMode.CLAMP);
    private final Shader pool = new RadialGradient(0,0,1,
            new int[]{0x79ffcd7c,0x2effa132,0x00fa6712},null,Shader.TileMode.CLAMP);
    private float fingertipX, fingertipY, workHeight;
    private Bitmap vista;
    private final android.content.res.Resources resources;
    private final RectF exterior = new RectF();
    private final Path petal = new Path();
    private final Path flame = new Path();
    private final Shader warmth = new RadialGradient(0,0,1f,
            new int[]{0xffffeda4,0xc4ff8b0e,0x00ff5700},new float[]{0,.17f,1},Shader.TileMode.CLAMP);
    private float focus, lastTime, lookX, lookY, goalX, goalY;
    private boolean interacting;
    private final Shader sunset = new RadialGradient(0, 0, 1f,
            new int[]{0xfffffae5, 0x9effe9aa, 0x00ffd67c}, null, Shader.TileMode.CLAMP);
    private final Shader vignette = new RadialGradient(0, 0, 1f,
            new int[]{0x00000000, 0x00000000, 0xa0000000}, new float[]{0f, .52f, 1f}, Shader.TileMode.CLAMP);
    private final long started = SystemClock.uptimeMillis();
    private float seconds;
    private float insetTop, stageHeight;
    private long reactionAt = -1L;
    private float reactionX;
    private float reactionY;

    WorkshopAtmosphere(Context context, int imageResource, Scene scene) {
        this.imageResource = imageResource;
        this.scene = scene;
        resources = context.getResources();
        objects = new StudioObjects(resources);
        petal.moveTo(-1,0);
        petal.cubicTo(-.34f,-.86f,.25f,-.75f,1,0);
        petal.cubicTo(.62f,.65f,-.63f,.72f,-1,0);
        light = new RadialGradient(0, 0, 1f, new int[]{(scene.light & 0xffffff) | 0x62_000000,
                (scene.light & 0xffffff) | 0x25_000000, scene.light & 0xffffff},
                new float[]{0f, .36f, 1f}, Shader.TileMode.CLAMP);
    }

    void react(float x, float y) {
        reactionX = x;
        reactionY = y;
        reactionAt = SystemClock.uptimeMillis();
    }

    float time() { return seconds; }
    float panX() { return lookX; }
    float panY() { return lookY; }
    float focus() { return focus; }

    // Only the distant layer moves with the camera. Touch coordinates stay on the work surface.
    void follow(View view, android.view.MotionEvent e, boolean consumed) {
        int action = e.getActionMasked();
        boolean tracking = consumed && (action == android.view.MotionEvent.ACTION_DOWN
                || action == android.view.MotionEvent.ACTION_MOVE);
        if (interacting != tracking && view.getParent() instanceof android.widget.LinearLayout group) {
            for (int i = group.indexOfChild(view)+1;i < group.getChildCount();i++) {
                View controls = group.getChildAt(i);
                controls.animate().alpha(tracking ? .08f : 1f)
                        .translationY(tracking ? controls.getHeight()*.78f : 0)
                        .setDuration(tracking ? 205 : 310).start();
            }
        }
        if(tracking){fingertipX=e.getX();fingertipY=e.getY();}
        interacting = tracking;
        goalX = interacting ? .5f - e.getX()/Math.max(1,view.getWidth()) : 0;
        goalY = interacting ? .5f - e.getY()/Math.max(1,view.getHeight()) : 0;
    }


    void locate(RectF bounds, float left, float top, float right, float bottom) {
        bounds.set(image.left + left * image.width(), image.top + top * image.height(),
                image.left + right * image.width(), image.top + bottom * image.height());
    }

    void draw(Canvas canvas, View view, float intensity) {
        float w = view.getWidth();
        float h = view.getHeight();
        workHeight=h;
        insetTop = view.getParent() instanceof WorkshopStage ? view.getTop() : 0;
        stageHeight = view.getParent() instanceof WorkshopStage parent ? parent.getHeight() : h;
        if (w <= 0 || h <= 0) return;
        canvas.save();
        canvas.translate(0,-insetTop);
        h = stageHeight;
        seconds = (SystemClock.uptimeMillis() - started) * .001f;
        float dt = Math.min(.06f, seconds-lastTime);
        lastTime = seconds;
        float k = 1-(float)Math.exp(-dt * (interacting ? 8 : 4));
        focus += ((interacting ? 1 : 0)-focus)*k;
        lookX += (goalX-lookX)*k;
        lookY += (goalY-lookY)*k;
        canvas.drawColor(scene.ground);
        if (photo == null) photo = BitmapFactory.decodeResource(resources,imageResource);
        if (photo != null) {
            float scale = 1.06f * Math.max(w / photo.getWidth(), h / photo.getHeight());
            float centerX = w * (.5f + .018f * wave(seconds * .31f));
            float centerY = h * (.5f + .014f * wave(seconds * .25f));
            float halfWidth = photo.getWidth() * scale * .5f;
            float halfHeight = photo.getHeight() * scale * .5f;
            image.set(centerX - halfWidth, centerY - halfHeight, centerX + halfWidth, centerY + halfHeight);
            if (insetTop>0 && scene==Scene.DYE) {
                float rx = Math.max(w*.54f, h*.32f);
                image.set(w*.5f-rx,-h*.12f,w*.5f+rx,h*1.02f);
                image.inset(-focus*w*.047f,-focus*h*.043f);
                image.offset(lookX*w*.044f,lookY*h*.035f);
            }
            if (scene == Scene.TYPE) {
                image.set(-w*.01f, -h*.01f, w*1.01f,h*1.01f);
                image.inset(-.071f*w*focus,-.071f*h*focus);
                image.offset(w*.02f*lookX, h*.02f*lookY);
            } else if (scene == Scene.PAPER) {
                image.inset(-.092f*w*focus,-.092f*h*focus);
                image.offset(w*.096f*lookX,h*.096f*lookY);
            }
            // The dolly ends on the worktable. Texture anchors (vat lip, ink pool,
            // wick) are all derived from this same projection.
            float approach=.074f*(float)Math.exp(-seconds*3.7f);
            image.inset(-approach*w,-approach*h);
            paint.setAlpha(255);
            canvas.drawBitmap(photo, null, image, paint);
        }
        halo(canvas, light, w * (.43f + .16f * wave(seconds * .40f)), h * .38f,
                w * .78f, h * .63f, 108 + (int) (intensity * 97f));
        halo(canvas, vignette, w * .5f, h * .48f, w * .8f, h * .78f, 255);
        if (scene != Scene.DYE) drawDust(canvas, w, h);
        if (scene == Scene.TYPE) night(canvas);

        canvas.restore();
        image.offset(0,-insetTop);
        if (LanternGallery.canAnimate(view)) {
            if(view.getParent() instanceof WorkshopStage parent) parent.postInvalidateOnAnimation();
            else view.postInvalidateOnAnimation();
        }
    }

    // The backdrop cross-fades as the actual artwork opens. Never used for PNG output.
    void outlook(Canvas c, float w, float h, float amount) {
        if (amount <= 0f) return;
        c.save();
        c.translate(0,-insetTop);
        h = stageHeight;
        boolean dye = scene == Scene.DYE;
        if (vista == null) vista = BitmapFactory.decodeResource(resources,
                dye ? R.drawable.craft_courtyard : R.drawable.craft_plum);
        float zoom = .009f + .23f*(1-amount) + .042f*focus;
        exterior.set(0,0,w,h);
        exterior.inset(-w*zoom,-h*zoom);
        exterior.offset(w*(.006f*wave(seconds*.68f)+lookX*.039f),h*(.005f*wave(seconds*.54f)+lookY*.036f));
        paint.setAlpha(Math.round(amount*255));
        c.drawBitmap(vista,null,exterior,paint);
        paint.setAlpha(255);
        float sx = exterior.left + exterior.width()*(dye ? .215f : .16f);
        float sy = exterior.top + exterior.height()*(dye ? .068f : .24f);
        halo(c,sunset,sx,sy,w*.48f,w*.47f,(int)(amount*(166+49*wave(seconds*2))));
        if (dye) {
            for(int i=0;i<3;i++) {
                float x = w*(.5f+.32f*wave(seconds*.42f+i*1.9f));
                halo(c,sunset,x,h*(.32f+.14f*i),w*.75f,h*.075f,(int)(amount*59));
            }
        } else {
            halo(c,warmth,.87f*w,.67f*h,w*.24f,w*.24f,(int)(amount*(147+47*wave(seconds*4))));
            for(int i=0;i<38;i++) {
                float x = w*(.31f+.082f*wave(i*72f)+.021f*wave(seconds*3+i));
                float y = h*(.848f+(i%19)*.006f);
                paint.setColor(((int)(amount*(93+91*wave(seconds*4.2f+i)))<<24)|0xfff7bc);
                c.drawLine(x,y,x+w*.045f,y,paint);
            }
        }
        petals(c,w,h,amount,14,0);
        halo(c,vignette,w*.5f,h*.45f,w*.85f,h*.89f,(int)(amount*172));
        c.restore();
    }

    void foreground(Canvas c,float w,float h,float amount) {
        petals(c,w,h,amount,6,14);
    }

    private void petals(Canvas c,float w,float h,float amount,int count,int first) {
        boolean dye = scene == Scene.DYE;
        for(int i=first;i<first+count;i++) {
            float t = seconds*(.113f+.018f*(i%5)) + .379f*i;
            float p = t%1;
            float phase = t*13 + i;
            float x = w*(.59f+.45f*wave(i*1.71f) - .29f*p + .142f*wave(phase));
            float y = h*(1.23f*p-.12f + .045f*wave(phase*1.44f));
            float r = w*(first>0 ? .018f : .010f)*(1+.21f*(i%4));
            float flip = wave(phase*1.28f);
            int color = dye ? (flip>0 ? 0xca1550 : 0xff5690) : (flip>0 ? 0xd44832 : 0xffb498);
            c.save();
            c.translate(x,y);
            c.rotate(phase*48);
            c.scale(r,r*flip);
            paint.setColor(((int)(amount*(first>0 ? 206 : 155))<<24)|color);
            c.drawPath(petal,paint);
            paint.setColor(((int)(amount*121)<<24)|0xffdebf);
            paint.setStrokeWidth(.095f);
            c.drawLine(-.92f,0,.22f,-.09f,paint);
            c.restore();
        }
        paint.setAlpha(255);
        paint.setStrokeWidth(0);
    }

    private void night(Canvas c) {
        float w = image.width(), h = image.height();
        c.save();
        c.translate(image.left,image.top);
        c.save();
        c.clipRect(.045f*w,0,.858f*w,.174f*h);
        for (int i=0;i<64;i++) {
            float x = w*(.052f+.802f*((i*.618034f)%1));
            float p = (seconds*(.64f+.25f*(i%7))+i*.413f)%1f;
            float y = (.229f*p-.034f)*h;
            paint.setColor(((36+i%6*15)<<24)|0xbce4ff);
            paint.setStrokeWidth(w*(.0009f+.00045f*(i%3)));
            c.drawLine(x,y,x-.002f*w,y+h*(.014f+.006f*(i%4)),paint);
            if(i%4==0) c.drawCircle(x,y+.014f*h,w*.0026f,paint);
        }
        c.restore();
        float flicker=flameMotion();
        float x = w*.092f, y = h*.158f;
        halo(c,warmth,x,y-.028f*h,w*.31f,h*.25f,(int)(115+55*flicker));
        halo(c,warmth,x,h*.45f,w*.14f,h*.13f,(int)(76+51*flicker));
        float tip = x+w*(.014f*wave(seconds*6.3f)+.008f*flicker);
        flame.rewind();
        flame.moveTo(x,y);
        flame.cubicTo(x-.018f*w,y-.019f*h,tip,y-.039f*h,tip,y-h*(.074f+.018f*flicker));
        flame.cubicTo(tip+.011f*w,y-.046f*h,x+.016f*w,y-.023f*h,x,y);
        paint.setColor(0xeafff4b0);
        c.drawPath(flame,paint);
        paint.setStyle(Paint.Style.STROKE);
        for (int i=0;i<4;i++) {
            float p = (seconds*.48f+i*.25f)%1;
            float y0 = y-(.071f+.112f*p)*h;
            float a = w*.022f*wave(seconds*2+p*10);
            flame.rewind();
            flame.moveTo(x+a,y0);
            flame.cubicTo(x+a,y0-.019f*h,x-a,y0-.029f*h,x-a*.6f,y0-.057f*h);
            paint.setColor(((int)(31*wave(p*3.14159f))<<24)|0xf9ebdd);
            paint.setStrokeWidth(.004f*w);
            c.drawPath(flame,paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeWidth(0);
        c.restore();
    }

    float flameMotion() {
        return .58f*wave(seconds*9)+.28f*wave(seconds*18.1f)+.14f*wave(seconds*27);
    }

    private void sunlitPaper(Canvas c,float w,float h) {
        float swing=wave(seconds*.78f);
        c.save();
        c.translate(w*(.46f+.096f*swing+lookX*.13f),h*.42f);
        c.rotate(-31+4*wave(seconds*.51f));
        c.scale(w*.73f,w);
        paint.setShader(window);
        paint.setAlpha(185);
        c.drawRect(0,-2,1,2,paint);
        c.translate(-1.13f,0);
        paint.setAlpha(130);
        c.drawRect(0,-2,1,2,paint);
        paint.setShader(null);
        c.restore();
        // Throw a soft branch shadow diagonally across the far edge of the sheet.
        for(int j=0;j<3;j++)
            objects.branch(c,true,w*(1.25f+.064f*swing+j*.008f),h*(.055f+j*.004f),
                    w*.86f,12+4*wave(seconds*.92f)+lookY*15,22,true);
        objects.branch(c,true,w*(1.06f+lookX*.11f),-w*.092f,w*.408f,
                6+3*wave(seconds*1.36f)+lookY*10,237,false);
        for(int j=0;j<7;j++) {
            float progress=(seconds*(.085f+.015f*(j%3))+j*.368f)%1;
            float x=w*(.92f-progress*.8f+.121f*wave(j+progress*12));
            float y=progress*h;
            c.save();c.translate(x,y);c.rotate(650*progress+j*47);
            float size=w*(.009f+.0023f*(j%4));
            c.scale(size,size*wave(j+progress*19));
            paint.setColor(0xd8d54324);
            c.drawPath(petal,paint);
            paint.setColor(0xabffd3a0);
            paint.setStrokeWidth(.13f);
            c.drawLine(-.87f,0,.24f,-.07f,paint);
            c.restore();
        }
    }

    void drawReaction(Canvas canvas, float width) {
        float h=workHeight;
        if(h<=0)return;
        canvas.save();
        canvas.clipRect(0,-insetTop,width,stageHeight-insetTop);
        switch(scene){
            case PAPER -> sunlitPaper(canvas,width,h);
            case DYE -> {
                float rotation=3+wave(seconds*1.41f)*5+lookX*12;
                objects.branch(canvas,false,-width*.1f,width*.065f,width*.67f,rotation,43,true);
                objects.branch(canvas,false,width*(-.083f+lookX*.11f),-width*.095f,
                        width*.46f,rotation,232,false);
            }
            case TYPE -> {
                float pulse=flameMotion();
                float wick=image.left+.092f*image.width(), flameY=image.top+.137f*image.height();
                halo(canvas,pool,wick,flameY,width*(.44f+.05f*pulse),width*.46f,(int)(170+60*pulse));
                halo(canvas,pool,wick+width*.18f,flameY+h*.29f,width*.52f,h*.63f,(int)(96+31*pulse));
                // Warm dust motes hover over the tray and catch the candlelight.
                for(int j=0;j<15;j++){
                    float life=(seconds*(.081f+j%3*.013f)+j*.347f)%1;
                    float x=width*(.08f+.047f*(j%8)+.034f*wave(seconds+j));
                    float y=h*(.72f-life*.65f);
                    paint.setColor(0xffffdb92);
                    paint.setAlpha((int)((127+31*pulse)*wave(life*3.14159f)));
                    canvas.drawCircle(x,y,width*(.0012f+.00068f*(j%3)),paint);
                }
            }
        }
        if(focus>.01f){
            halo(canvas,occlusion,fingertipX+.059f*width,fingertipY+.102f*width,
                    width*.145f,width*.22f,(int)(136*focus));
            halo(canvas,sunset,fingertipX-width*.016f,fingertipY-width*.023f,
                    width*.075f,width*.065f,(int)(98*focus));
        }
        canvas.restore();
        if (reactionAt < 0L) return;
        float age = (SystemClock.uptimeMillis() - reactionAt) / 680f;
        if (age >= 1f) return;
        float r = width * (.08f + .21f * age);
        halo(canvas, light, reactionX, reactionY, r, r, (int) (212f * (1f - age)));
    }

    private void drawDust(Canvas canvas, float width, float height) {
        for (int i = 0; i < 27; i++) {
            float life = (seconds * (.034f + .003f * (i % 4)) + i * .173f) % 1f;
            float x = width * (.20f + (i % 7) * .096f + .042f * wave(seconds * .5f + i));
            float y = height * (.12f + (1f - life) * .66f);
            int alpha = (int) ((96 - (i % 4) * 11) * wave(life * (float) Math.PI));
            paint.setColor((alpha << 24) | (scene.light & 0xffffff));
            canvas.drawCircle(x, y, Math.max(.75f, width * (.0009f + .0005f * (i % 3))), paint);
        }
    }

    private void halo(Canvas canvas, Shader shader, float x, float y, float width, float height, int alpha) {
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(width, height);
        paint.setShader(shader);
        paint.setAlpha(alpha);
        canvas.drawCircle(0, 0, 1f, paint);
        paint.setShader(null);
        paint.setAlpha(255);
        canvas.restore();
    }

    private static float wave(float angle) { return (float) Math.sin(angle); }
}
