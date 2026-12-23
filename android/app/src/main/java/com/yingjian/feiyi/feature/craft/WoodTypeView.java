package com.yingjian.feiyi.feature.craft;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.os.SystemClock;

import androidx.annotation.Nullable;

import com.yingjian.feiyi.R;

import java.util.Random;
import java.util.List;
import java.util.Collections;
import java.util.function.DoubleConsumer;

public final class WoodTypeView extends View {
    enum Stage { COMPOSE, INK, COVERED, RESULT }

    interface InkListener {
        void brush(int slot, float amount);
    }

    interface SwapListener {
        void swap(int from, int to);
    }

    static final Typeface TYPEFACE = Typeface.create("serif", Typeface.BOLD);
    static final int CAPACITY = 16;
    private static final int[] INKS={0xff221d16,0xffa32714,0xff143c66};
    private boolean horizontal,dragSeal;
    private int paperTone,inkTone;
    float sealX=77,sealY=400;
    private final Bitmap brushHead;
    private final Rect brushSource=new Rect();
    private final RectF brushDest=new RectF(-42,-149,42,-9);
    private final Paint timber=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF grip=new RectF(-60,-27,60,14);

    void format(boolean horizontal,int paperTone,int inkTone) {
        if(this.horizontal!=horizontal || this.paperTone!=paperTone || this.inkTone!=inkTone)
            printFace=null;
        this.horizontal=horizontal;
        this.paperTone=paperTone;
        this.inkTone=inkTone;
    }
    private static final int WIDTH = 360;
    private static final int HEIGHT = 480;
    private static final int PAPER_MESH = 32;
    private final Paint silk = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Shader damask = new LinearGradient(20,0,340,0,
            new int[]{0xff172729,0xff40605b,0xff203736,0xff385852,0xff121e20},null,Shader.TileMode.CLAMP);
    private final Shader wet = new LinearGradient(0,-7,0,7,
            new int[]{0x00120d0a,0x8c8999ae,0xbbffe3a3,0x00211d1c},
            new float[]{0,.44f,.55f,1},Shader.TileMode.CLAMP);
    private long impactAt = -10000;
    private int impactSlot = -1;
    private static final PorterDuffXfermode LIFT_INK = new PorterDuffXfermode(PorterDuff.Mode.DST_OUT);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF tile = new RectF();
    private final RectF glyphBounds = new RectF();
    private final Rect woodSample = new Rect();
    private final RectF sheet = new RectF(43, 47, 317, 433);
    private final RectF tray = new RectF(60, 71, 300, 413);
    private final RectF inkPool = new RectF();
    private final Path outline = new Path();
    private final Bitmap wood;
    private final Bitmap paper;
    private final Bitmap inkGrain = makeInkGrain();
    private final WorkshopAtmosphere atmosphere;
    private final Shader printLight = new LinearGradient(0f, -26f, 0f, 26f,
            new int[]{0x00ffdcac, 0x56ffdcac, 0x00ffdcac}, null, Shader.TileMode.CLAMP);
    private final RectF printBounds = new RectF(0, 0, WIDTH, HEIGHT);
    private final float[] paperPoints = new float[(PAPER_MESH + 1) * (PAPER_MESH + 1) * 2];
    private final int[] paperLight = new int[paperPoints.length / 2];
    private final int[] printReveal = new int[paperLight.length];
    private final float touchSlop;
    private Bitmap printFace;
    // The rubbing preview is a reduced proof. Its opacity follows local pressure on the mesh.
    private Bitmap proof;
    private final int[] pressureInk=new int[(PAPER_MESH+1)*(PAPER_MESH+1)];
    private void rub(float x,float y) {
        if (proof==null) {
            proof=Bitmap.createBitmap(360,480,Bitmap.Config.ARGB_8888);
            Canvas preview=new Canvas(proof);
            preview.scale(360f/sheet.width(),480f/sheet.height());
            preview.translate(-sheet.left,-sheet.top);
            drawPrint(preview,false);
        }
        for(int i=0;i<pressureInk.length;i++){
            float dx=paperPoints[2*i]-x,dy=paperPoints[2*i+1]-y;
            float pressure=Math.max(0,1-dx*dx/4100f-dy*dy/1350f);
            int alpha=Math.min(160,(pressureInk[i]>>>24)+Math.round(pressure*64));
            pressureInk[i]=(alpha<<24)|0x00ffffff;
        }
        invalidate();
    }
    private final Paint cinnabar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String seal = "";
    private final StudioLight lighting = new StudioLight();
    private float stamp = 1f;
    private static final float CONTACT = .41f;
    private List<WoodGlyph> letters = Collections.emptyList();
    private float[] ink = new float[CAPACITY];
    private int lineSlots;
    private Stage stage = Stage.COMPOSE;
    private float transition = 1f;
    private boolean brushing, automatic, rubbing;
    private float brushTilt;
    private final float[] strokeX = new float[30], strokeY = new float[30], strokeAt = new float[30];
    private int trail;
    private final Paint beam = new Paint();
    private final Shader sun = new LinearGradient(-72, 0, 72, 0,
            new int[]{0x00ffba65,0x24ffba65,0x64ffda89,0x1fffe6b2,0x00ffba65},
            null, Shader.TileMode.CLAMP);
    private float lastX;
    private float lastY;
    private InkListener listener;
    private SwapListener swapListener;
    private int pressedSlot = -1;
    private int targetSlot = -1;
    private int selectedSlot = -1;
    private boolean dragging;
    private float startX;
    private float startY;
    private float dragX;
    private float dragY;
    private DoubleConsumer revealListener;
    private boolean lifting;
    private float gripX;
    private float gripY;
    private float lift;
    private long insertedAt;
    private int displayedLetters;

    public WoodTypeView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize=2;
        brushHead=BitmapFactory.decodeResource(getResources(),R.drawable.craft_ink_brush,options);
        brushSource.set(0,0,brushHead.getWidth(),brushHead.getHeight()*88/100);
        wood = loadStock(R.drawable.craft_type_wood, .97f, .81f, .63f, -20f, -22f, -23f);
        paper = loadStock(R.drawable.craft_type_paper, .28f, .28f, .29f, 194f, 183f, 164f);
        atmosphere = new WorkshopAtmosphere(context, R.drawable.craft_study, WorkshopAtmosphere.Scene.TYPE);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        paint.setTypeface(TYPEFACE);
        paint.setTextAlign(Paint.Align.CENTER);
    }

    void setInkListener(InkListener listener) {
        this.listener = listener;
    }

    void setSwapListener(SwapListener listener) {
        swapListener = listener;
    }

    void setRevealListener(DoubleConsumer listener) {
        revealListener = listener;
    }

    void show(Stage stage, List<WoodGlyph> letters, float[] ink, float transition, int lineSlots) {
        if (stage == Stage.COMPOSE && displayedLetters < letters.size()) {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            insertedAt = SystemClock.uptimeMillis();
            impactAt = insertedAt + 286;
            impactSlot = letters.size()-1;
        }
        displayedLetters = letters.size();
        this.stage = stage;
        this.letters = letters;
        this.ink = ink;
        this.transition = transition;
        this.lineSlots = lineSlots;
        if (stage != Stage.INK) brushing = automatic = false;
        if (stage != Stage.COVERED) {
            rubbing = false;
            if(proof!=null){proof=null;java.util.Arrays.fill(pressureInk,0);}
        }
        if (stage != Stage.COMPOSE || selectedSlot >= letters.size()) selectedSlot = -1;
        if (stage != Stage.COMPOSE || pressedSlot >= letters.size()) clearDrag();
        if (stage != Stage.RESULT) printFace = null;
        if (stage != Stage.COVERED) lifting = false;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        atmosphere.draw(canvas, this, stage == Stage.RESULT ? .9f : .25f);
        drawInkPool(canvas);
        float scale = scale();
        if (scale <= 0f) return;
        canvas.save();
        canvas.translate((getWidth() - WIDTH * scale) / 2f, (getHeight() - HEIGHT * scale) / 2f);
        canvas.scale(scale, scale);
        if(stage==Stage.RESULT || lifting) {
            float breath = (float)Math.sin((lifting ? lift : transition)*Math.PI);
            float impact = Math.max(0f, (stamp - CONTACT) / (1f - CONTACT));
            float recoil = (float)Math.sin(impact*14) * (1-impact)*(1-impact);
            canvas.translate(0, 4.5f*recoil);
            float z=1-.108f*breath;
            canvas.scale(z,z,180,240);
            canvas.rotate(-4.6f*breath,180,240);
        }
        if (stage == Stage.RESULT && transition == 1f) {
            drawMount(canvas,1);
            drawMovingPaper(canvas, true, 1f);
            drawSpindles(canvas, 1f);
            imprint(canvas);
            sweepPrintLight(canvas);
            if (stamp < 1f) drawStamp(canvas);
        } else {
            if (stage == Stage.RESULT || lifting) {
                float opening = lifting ? lift : transition;
                int layer = canvas.saveLayerAlpha(tray.left - 12, tray.top - 12, tray.right + 12,
                        tray.bottom + 12, Math.round(255f * (1f - smooth((opening - .4f) / .6f))));
                drawTray(canvas);
                canvas.restoreToCount(layer);
                float spread = smooth((opening-.48f)/.52f);
                drawMount(canvas, spread);
                drawMovingPaper(canvas, true, opening);
                drawSpindles(canvas, spread);
            } else {
                drawTray(canvas);
                if (stage == Stage.COMPOSE || stage == Stage.INK) drawSun(canvas);
                if (stage == Stage.COVERED) {
                    drawMovingPaper(canvas, false, Math.min(1, transition / .56f));
                    if (rubbing) drawRubber(canvas, lastX, lastY, 1);
                    else if (transition > .47f && transition < 1) {
                        float f = (transition - .47f) / .53f;
                        drawRubber(canvas, 180 + 46 * (float) Math.sin(13*f), 75 + f * 330,
                                Math.min(1f, Math.min(f, 1-f) * 9));
                    }
                }
                if (stage == Stage.INK) drawInkTrail(canvas);
                if (brushing || automatic) drawBrush(canvas);
                if (dragging) drawDraggedTile(canvas);
                if (stage == Stage.COMPOSE) drawShavings(canvas);
            }
        }
        canvas.restore();
        lighting.reveal(canvas,this,lifting ? lift : stage == Stage.RESULT ? transition : 0,atmosphere.time());
        atmosphere.drawReaction(canvas, getWidth());
    }

    private void drawMount(Canvas canvas,float f) {
        if (f<=0) return;
        canvas.save();
        canvas.scale(.84f+.16f*f,.045f+.955f*f,180,240);
        silk.setColor(0x79170702);
        canvas.drawRoundRect(29,27,347,477,5,5,silk);
        silk.setShader(damask);
        silk.setAlpha(255);
        canvas.drawRect(24,16,336,464,silk);
        silk.setShader(null);
        atmosphere.objects.silk(canvas,24,16,336,464);
        silk.setColor(0xb6edc485);
        silk.setStrokeWidth(.8f);
        silk.setStyle(Paint.Style.STROKE);
        canvas.drawRect(28,24,332,456,silk);
        canvas.drawRect(40,44,320,436,silk);
        silk.setStyle(Paint.Style.FILL);
        canvas.restore();
    }

    // The rollers retain their diameter while the silk unrolls behind the sheet.
    private void drawSpindles(Canvas canvas, float spread) {
        if (spread <= 0) return;
        float distance = 10 + 214*spread;
        int alpha = Math.round(255*smooth(spread*7));
        for (int side = -1; side <= 1; side += 2) {
            canvas.save();
            canvas.translate(0,240 + side*distance);
            canvas.scale(.84f+.16f*spread, 1f, 180, 0);
            silk.setColor(((alpha/3)<<24) | 0x220900);
            canvas.drawRoundRect(13,-2,352,12,5,5,silk);
            atmosphere.objects.rail(canvas,false,180,0,347,alpha);
            float glint = 4*(float)Math.sin(side*distance*.11f);
            silk.setColor(((alpha/2)<<24) | 0xffe5a1);
            canvas.drawRect(27,glint-1,333,glint,silk);
            canvas.restore();
        }
        silk.setAlpha(255);
    }

    private void drawShavings(Canvas c) {
        float t = (SystemClock.uptimeMillis()-impactAt)/590f;
        if(t<0 || t>=1 || impactSlot<0 || impactSlot>=letters.size()) return;
        placeTile(impactSlot);
        for(int i=0;i<21;i++) {
            float dx = (float)Math.sin(i*37.2);
            float x = tile.centerX()+dx*(tile.width()*.4f + (26+i%6*9)*t);
            float y = tile.bottom + 84*t*t - (66+i%5*19)*t;
            c.save();
            c.translate(x,y);
            c.rotate(i*31+272*t);
            paint.setColor(((int)(225*(1-t))<<24) | (i%2==0 ? 0xdf9b4e : 0xffdd8f));
            c.drawOval(-.9f,-2-i%3,.9f,2,paint);
            c.restore();
        }
    }

    private void drawSun(Canvas canvas) {
        float t = atmosphere.time();
        canvas.save();
        canvas.clipRect(tray);
        canvas.translate(103 + 94*(float)Math.sin(t*.91),240);
        canvas.rotate(28 + 6*(float)Math.cos(t*1.46));
        beam.setShader(sun);
        beam.setAlpha(108+(int)(43*Math.sin(t*9)));
        canvas.drawRect(-72,-340,72,340,beam);
        beam.setShader(null);
        canvas.restore();
    }

    private void drawInkPool(Canvas canvas) {
        atmosphere.locate(inkPool, .93f, .386f, 1.10f, .478f);
        canvas.save();
        canvas.translate(inkPool.centerX(), inkPool.centerY());
        canvas.scale(inkPool.width() * .5f, inkPool.height() * .5f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        float time = atmosphere.time();
        for (int i = 0; i < 4; i++) {
            float edge = (time * (brushing ? .76f : .39f) + i * .25f) % 1f;
            float radius = .28f + edge * .72f;
            paint.setColor(((int) (166f * (1f - edge)) << 24) | 0xffbd78);
            paint.setStrokeWidth(.013f + (1f - edge) * .022f);
            canvas.drawArc(-radius, -radius, radius, radius, 13f + i * 42f + 38f * edge, 98f, false, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        canvas.restore();
    }

    private void sweepPrintLight(Canvas canvas) {
        canvas.save();
        canvas.clipPath(outline);
        float y = sheet.top - 26f + (sheet.height() + 52f) * ((atmosphere.time() * .17f) % 1f);
        canvas.translate(0f, y);
        paint.setShader(printLight);
        paint.setAlpha(120);
        canvas.drawRect(sheet.left - 18f, -26f, sheet.right + 18f, 26f, paint);
        paint.setShader(null);
        paint.setAlpha(255);
        canvas.restore();
    }

    Bitmap renderPrint() { return renderPrint(true); }

    private Bitmap renderPrint(boolean signed) {
        Bitmap image = Bitmap.createBitmap(1080, 1440, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        canvas.scale(image.getWidth() / sheet.width(), image.getHeight() / sheet.height());
        canvas.translate(-sheet.left, -sheet.top);
        drawPrint(canvas, signed);
        return image;
    }

    private void drawTray(Canvas canvas) {
        for (int depth = 10; depth > 2; depth -= 2) {
            paint.setColor(0x1839291e);
            canvas.drawRoundRect(tray.left - depth * .25f, tray.top + 4f, tray.right + depth * .75f,
                    tray.bottom + depth, 6, 6, paint);
        }
        canvas.save();
        outline.rewind();
        outline.addRoundRect(tray, 3, 3, Path.Direction.CW);
        canvas.clipPath(outline);
        paint.setAlpha(255);
        canvas.drawBitmap(wood, null, tray, paint);
        paint.setColor(0x48362316);
        canvas.drawRect(tray, paint);
        canvas.restore();

        paint.setColor(0x922f190b);
        canvas.drawRect(77, 89, 283, 394, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f);
        paint.setColor(0x9fefc789);
        canvas.drawRect(65, 76, 295, 408, paint);
        paint.setColor(0xff46270e);
        canvas.drawRect(75, 87, 285, 396, paint);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 4; i++) {
            float bx = i%2 == 0 ? 68 : 292, by = i<2 ? 79 : 405;
            paint.setColor(0xff59321d);
            canvas.drawCircle(bx, by+1, 4, paint);
            paint.setColor(0xffc0904f);
            canvas.drawCircle(bx, by, 3, paint);
            paint.setColor(0xfff6d496);
            canvas.drawCircle(bx-1, by-1, 1, paint);
        }
        paint.setColor(0x46624a34);
        canvas.drawRect(77, 89, 283, 95, paint);
        int slots = lineSlots;
        for (int i = 0; i < slots; i++) {
            placeTile(i);
            if (i < letters.size() && (!dragging || i != pressedSlot)) {
                float age = (SystemClock.uptimeMillis() - insertedAt) / 440f;
                if (stage == Stage.COMPOSE && i == letters.size() - 1 && age < 1f) {
                    canvas.save();
                    float fall = 1f - age;
                    float bounce = age < .65f ? 0 : 10 * (float) Math.sin((age - .65f) * 9);
                    canvas.translate(18f * fall, -94f * Math.max(0, 1-age/.65f) - bounce);
                    canvas.rotate(21f * fall, tile.centerX(), tile.centerY());
                    drawTile(canvas, i, false);
                    canvas.restore();
                } else drawTile(canvas, i, false);
            } else {
                paint.setColor(0x99401f0d);
                canvas.drawRoundRect(tile.left, tile.top-2, tile.right, tile.bottom+1, 3, 3, paint);
                paint.setColor(0x29ffe6b0);
                canvas.drawRoundRect(tile, 2f, 2f, paint);
            }
            boolean prompted = lineSlots != 0 && stage == Stage.COMPOSE && i == letters.size()
                    && !dragging && selectedSlot < 0;
            if (prompted || i == (dragging ? targetSlot : selectedSlot)) drawSlotOutline(canvas);
        }
    }

    private void drawTile(Canvas canvas, int slot, boolean lifted) {
        float depth = lifted ? 8f : 4f;
        float oscillation=atmosphere.flameMotion();
        float elevation=lifted?2.3f:1;
        float dx=(tile.centerX()-20)*.041f*elevation*(1+.24f*oscillation);
        float dy=(tile.centerY()-28)*.022f*elevation*(1+.19f*oscillation);
        paint.setColor(0x6230190c);
        canvas.drawRoundRect(tile.left+dx,tile.top+dy,tile.right+dx,tile.bottom+dy,4,4,paint);
        paint.setColor(0x62331507);
        canvas.drawRoundRect(tile.left+depth,tile.top+depth,tile.right+depth*(1.55f+.22f*oscillation),tile.bottom+depth*1.7f,4,4,paint);
        paint.setColor(lifted ? 0x693b2a21 : 0x4231241b);
        canvas.drawRoundRect(tile.left + 1f, tile.top + depth, tile.right + depth, tile.bottom + depth + 2f,
                3, 3, paint);
        paint.setColor(0xff66442d);
        canvas.drawRoundRect(tile.left, tile.top + 3, tile.right + 1f, tile.bottom + 4f, 3, 3, paint);
        int seed = letters.get(slot).key().hashCode() & 0x7fffffff;
        int width = wood.getWidth() / 2;
        int left = seed % (wood.getWidth() - width + 1);
        int top = (seed / 13) % (wood.getHeight() - width + 1);
        woodSample.set(left, top, left + width, top + width);
        canvas.save();
        outline.rewind();
        outline.addRoundRect(tile, 3, 3, Path.Direction.CW);
        canvas.clipPath(outline);
        paint.setAlpha(255);
        canvas.drawBitmap(wood, woodSample, tile, paint);
        paint.setColor((19 + seed % 24) << 24 | 0x382317);
        canvas.drawRect(tile, paint);
        paint.setColor(0x5edbb989);
        canvas.drawLine(tile.left, tile.top + 1, tile.right, tile.top + 1, paint);
        canvas.drawLine(tile.left + 1, tile.top, tile.left + 1, tile.bottom, paint);
        paint.setColor(0x8942281a);
        canvas.drawLine(tile.left, tile.bottom - 1, tile.right, tile.bottom - 1, paint);

        canvas.scale(-1f, 1f, tile.centerX(), tile.centerY());
        float x = tile.centerX();
        float textSize = Math.min(tile.width(),tile.height())*.83f;
        float baseline = tile.centerY() + textSize*.33f;
        paint.setTextSize(textSize);
        paint.setColor(0xff321904);
        drawGlyph(canvas,slot,x-2.4f,baseline+3.2f);
        paint.setColor(0xff593b27);
        drawGlyph(canvas, slot, x - 1.55f, baseline + 1.85f);
        paint.setColor(0xffd8b080);
        drawGlyph(canvas, slot, x + .5f, baseline - .6f);
        paint.setColor(blend(letters.get(slot).handwriting()==null ? 0xffe6c58c : 0xffffdf9a, INKS[inkTone], ink[slot]));
        drawGlyph(canvas, slot, x, baseline);
        if (ink[slot] > 0f) {
            float sheen = .5f + .5f * (float) Math.sin(atmosphere.time() * 3.1f - slot * .54f);
            float y = tile.top + sheen * tile.height();
            canvas.save();
            canvas.translate(0, y);
            if (letters.get(slot).handwriting() == null) {
                paint.setShader(wet);
            } else {
                canvas.clipRect(tile.left,-2.2f,tile.right,2.2f);
                paint.setColor(0xffc3aa83);
            }
            paint.setAlpha((int)(Math.min(1,ink[slot])*195));
            drawGlyph(canvas, slot, x, baseline-y);
            paint.setShader(null);
            paint.setAlpha(255);
            canvas.restore();
        }
        canvas.restore();
    }

    private void drawGlyph(Canvas canvas, int slot, float x, float baseline) {
        WoodGlyph glyph = letters.get(slot);
        if (glyph.handwriting() == null) {
            canvas.drawText(glyph.label(), x, baseline, paint);
            return;
        }
        float size = paint.getTextSize();
        float top = baseline - size * .83f;
        glyphBounds.set(x - size / 2, top, x + size / 2, top + size);
        paint.setColorFilter(new PorterDuffColorFilter(paint.getColor() | 0xff000000, PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(glyph.handwriting(), null, glyphBounds, paint);
        paint.setColorFilter(null);
    }

    private void drawSlotOutline(Canvas canvas) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.2f);
        paint.setColor(0xfff1cf97);
        canvas.drawRoundRect(tile.left - 2, tile.top - 2, tile.right + 2, tile.bottom + 2, 4, 4, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawDraggedTile(Canvas canvas) {
        placeTile(pressedSlot);
        tile.offset(dragX - startX, dragY - startY - 5f);
        canvas.save();
        canvas.scale(1.055f, 1.055f, tile.centerX(), tile.centerY());
        drawTile(canvas, pressedSlot, true);
        canvas.restore();
    }

    void inkPass(float t) {
        automatic = t < 1;
        float position = Math.min(.999f, t) * letters.size();
        int slot = (int) position;
        placeTile(slot);
        lastX = tile.centerX() + 8 * (float) Math.sin(t * 17);
        lastY = tile.top + tile.height() * (position - slot);
        for (int i = 0; i <= slot; i++) ink[i] = Math.max(ink[i], smooth(position-i));
        trailPoint();
    }

    private void trailPoint() {
        int previous = (trail+strokeX.length-1)%strokeX.length;
        float speed=(float)Math.hypot(lastX-strokeX[previous],lastY-strokeY[previous]);
        if(speed>1 || automatic) CraftFeedback.playAt(this,CraftFeedback.BRUSH,lastX/WIDTH,
                automatic ? .87f : Math.min(1.23f,.5f+speed*.056f));
        strokeX[trail] = lastX;
        strokeY[trail] = lastY;
        strokeAt[trail] = atmosphere.time() + .65f;
        trail = (trail+1) % strokeAt.length;
    }

    private void drawInkTrail(Canvas canvas) {
        canvas.save();
        for (int i = 0; i < letters.size(); i++) {
            placeTile(i);
            canvas.save();
            canvas.clipRect(tile);
            for (int j = 0; j < strokeAt.length; j++) {
                float left = (strokeAt[j] - atmosphere.time()) / .65f;
                if (left <= 0 || !tile.contains(strokeX[j], strokeY[j])) continue;
                paint.setColor(((int) (left * 58) << 24) | 0x130e09);
                canvas.drawOval(strokeX[j]-28, strokeY[j]-10, strokeX[j]+28, strokeY[j]+10, paint);
                int prev=(j+strokeAt.length-1)%strokeAt.length;
                if (strokeAt[j]>strokeAt[prev] && strokeAt[j]-strokeAt[prev]<.112f &&
                        Math.abs(strokeX[j]-strokeX[prev])<35 && Math.abs(strokeY[j]-strokeY[prev])<48) {
                    paint.setStrokeWidth(.85f);
                    for(int hair=-7;hair<=7;hair++) {
                        float shift = (float)Math.sin(hair*3.73f)*1.5f;
                        float x=hair*3.25f;
                        paint.setColor(((int)(left*(hair%4==0?59:86))<<24) | (hair%4==0?0xffdc9f:0x120905));
                        canvas.drawLine(strokeX[prev]+x,strokeY[prev],strokeX[j]+x+shift,strokeY[j],paint);
                    }
                }
            }
            canvas.restore();
        }
        canvas.restore();
    }

    private void drawRubber(Canvas canvas, float x, float y, float scale) {
        canvas.save();
        canvas.translate(x,y);
        canvas.scale(scale, scale);
        canvas.rotate(-13);
        paint.setColor(0x632a180d);
        canvas.drawRoundRect(-57,-18,64,32,10,10,paint);
        paint.setColor(0xff442a1f);
        canvas.drawRoundRect(-60,-24,60,22,8,8,paint);
        timber.setAlpha(255);
        canvas.drawBitmap(wood,null,grip,timber);
        paint.setColor(0x66bc6f20);
        canvas.drawRoundRect(-60,-27,60,14,8,8,paint);
        paint.setColor(0xffebbc7c);
        for(int j = -51; j <= 51; j += 3) canvas.drawLine(j, 13, j, 19, paint);
        paint.setColor(0xff643419);
        canvas.drawRoundRect(-38,-21,38,3,10,10,paint);
        paint.setColor(0xffc78242);
        canvas.drawRoundRect(-37,-24,37,-6,10,10,paint);
        canvas.restore();
    }

    private void drawBrush(Canvas canvas) {
        canvas.save();
        canvas.translate(lastX, lastY);
        canvas.rotate(-12 + brushTilt);
        paint.setColor(0x6333251b);
        canvas.drawOval(-31, -7, 38, 15, paint);
        paint.setStrokeWidth(1.8f);
        for (int i = -29; i <= 29; i++) {
            float bend = brushTilt * .23f + 1.4f * (float) Math.sin(i*2+atmosphere.time()*14);
            paint.setColor(i%4 == 0 ? 0xff594237 : 0xff191412);
            canvas.drawLine(i*.87f,-21,i + bend,6+i%3,paint);
        }
        canvas.drawBitmap(brushHead,brushSource,brushDest,timber);
        canvas.restore();
    }

    private void placeTile(int i) {
        int count=Math.max(1,lineSlots);
        int across,down,row,col;
        if(horizontal) {
            across=count<=7 ? count : (count==9 || count==10 ? 5 : 4);
            down=(count+across-1)/across;
            row=i/across;
            col=across-1-i%across;
        } else {
            down=count<=7 ? count : (count==9 || count==10 ? 5 : 4);
            across=(count+down-1)/down;
            col=i/down;
            row=i%down;
        }
        float pitchX=Math.min(98,193f/across),pitchY=Math.min(96,291f/down);
        float x=180+(col-(across-1)*.5f)*pitchX;
        float y=241+(row-(down-1)*.5f)*pitchY;
        float w=Math.min(pitchX-5,pitchY*1.28f)*.5f;
        float h=Math.min(pitchY-5,pitchX*1.28f)*.5f;
        tile.set(x-w,y-h,x+w,y+h);
    }

    void setSeal(String value, float t) {
        boolean strikes = stamp < CONTACT && t >= CONTACT && !value.isEmpty();
        if (strikes) {
            CraftFeedback.play(this, CraftFeedback.SEAL);
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            atmosphere.react(getWidth()*.28f,getHeight()*.82f);
        }
        seal = value;
        stamp = t;
        invalidate();
    }

    private void drawStamp(Canvas canvas) {
        float lift = 1f - smooth(stamp / CONTACT) + smooth((stamp - .57f) / .43f);
        canvas.save();
        canvas.translate(sealX,sealY);
        cinnabar.setStyle(Paint.Style.FILL);
        cinnabar.setColor(0x642c1309);
        canvas.drawRoundRect(-19+lift*22,-16,24+lift*22,25,4,4,cinnabar);
        canvas.translate(28*lift,-125*lift);
        canvas.rotate(-3 + 13 * lift);
        int alpha = Math.round(255 * (1 - smooth((lift - .65f)/.35f))) << 24;
        cinnabar.setColor(alpha | 0x9e2119);
        canvas.drawRoundRect(-21,-21,21,21,3,3,cinnabar);
        cinnabar.setColor(alpha | 0x472018);
        canvas.drawRoundRect(-21,-33,21,18,3,3,cinnabar);
        cinnabar.setColor(alpha | 0xc5843c);
        canvas.drawRect(-21,8,21,11,cinnabar);
        cinnabar.setColor(alpha | 0x802e1e);
        canvas.drawRoundRect(-21,-36,21,5,4,4,cinnabar);
        cinnabar.setColor(alpha | 0xf2c981);
        canvas.drawCircle(0,-16,12,cinnabar);
        cinnabar.setColor(alpha | 0x862916);
        canvas.drawCircle(-1,-18,10,cinnabar);
        canvas.restore();
    }

    private void imprint(Canvas canvas) {
        if (seal.isEmpty() || stamp < CONTACT) return;
        canvas.save();
        canvas.translate(sealX,sealY);
        canvas.rotate(-3);
        cinnabar.setColor(0xe6aa271a);
        cinnabar.setStyle(Paint.Style.STROKE);
        cinnabar.setStrokeWidth(2);
        canvas.drawRoundRect(-18,-18,18,18,2,2,cinnabar);
        cinnabar.setStyle(Paint.Style.FILL);
        cinnabar.setTextAlign(Paint.Align.CENTER);
        cinnabar.setTypeface(TYPEFACE);
        int count = seal.codePointCount(0,seal.length());
        for (int i=0; i<count; i++) {
            boolean tall = count == 1 || (count == 3 && i == 0);
            float x = count <= 2 ? 0 : (i < count-2 ? 8 : -8);
            float y = tall ? 0 : ((count-i)%2 == 0 ? -8 : 8);
            int start = seal.offsetByCodePoints(0,i);
            int end = start + Character.charCount(seal.codePointAt(start));
            cinnabar.setTextSize(count == 1 ? 29 : 15);
            canvas.save();
            canvas.scale(count == 2 ? 1.65f : 1f, count == 3 && tall ? 1.8f : 1f,x,y);
            canvas.drawText(seal,start,end,x,y-(cinnabar.ascent()+cinnabar.descent())*.5f,cinnabar);
            canvas.restore();
        }
        canvas.restore();
    }

    private void drawPrint(Canvas canvas, boolean signed) {
        paint.setAlpha(255);
        canvas.drawBitmap(paper, null, sheet, paint);
        if(paperTone!=0) {
            paint.setColor(paperTone==1 ? 0x47d39428:0x56438789);
            canvas.drawRect(sheet,paint);
            if(paperTone==1) {
                Random flecks=new Random(357);
                paint.setColor(0x99ad7723);
                for(int j=0;j<410;j++){
                    float u=sheet.left+flecks.nextFloat()*sheet.width();
                    float v=sheet.top+flecks.nextFloat()*sheet.height();
                    canvas.drawOval(u,v,u+.35f+flecks.nextFloat()*2,v+.85f,paint);
                }
            }
        }
        int layer = canvas.saveLayer(sheet, null);
        for (int i = 0; i < letters.size(); i++) {
            if (ink[i] <= 0f) continue;
            placeTile(i);
            float textSize = Math.min(tile.width(),tile.height())*.97f;
            paint.setTextSize(textSize);
            float x = WIDTH - tile.centerX();
            float baseline = tile.centerY() + textSize*.33f;
            float density = (float) Math.sqrt(Math.min(1, ink[i] / 1.45f));
            paint.setColor(0xff3c3022);
            paint.setAlpha(Math.round(45f * density));
            drawGlyph(canvas, i, x + .6f, baseline + .32f);
            paint.setColor(INKS[inkTone]);
            paint.setAlpha(Math.round(230 * density));
            drawGlyph(canvas, i, x, baseline);
        }
        paint.setAlpha(255);
        paint.setXfermode(LIFT_INK);
        canvas.drawBitmap(inkGrain, null, printBounds, paint);
        paint.setXfermode(null);
        canvas.restoreToCount(layer);
        if (signed) imprint(canvas);
    }

    private void drawMovingPaper(Canvas canvas, boolean revealing, float progress) {
        float wave = (float) Math.sin(Math.PI * progress);
        float slide = revealing ? 0f : 1f - progress;
        float mounted = revealing ? smooth((progress-.48f)/.52f) : 0;
        float wind = !lifting && !rubbing && progress == 1f
                ? .5f + .5f * (float) Math.sin(atmosphere.time() * 2.4f) : 0f;
        wind *= 1-mounted;
        for (int row = 0; row <= PAPER_MESH; row++) {
            float y = row / (float) PAPER_MESH;
            for (int col = 0; col <= PAPER_MESH; col++) {
                float x = col / (float) PAPER_MESH;
                int index = row * (PAPER_MESH + 1) + col;
                float corner = (1f - y) * (1f - y) * (.35f + .65f * x);
                float fringe = x * x * (1f - y) * (1f - y) * wind * .52f;
                float front = .70f * y + .15f * (1f - x) - progress;
                float ridge = revealing ? wave * (float) Math.exp(-front * front * 87f) : 0;
                float bend = (revealing ? wave * corner : slide * corner) + fringe;
                paperPoints[index * 2] = sheet.left + x * sheet.width() + bend * 33f - slide * 26f;
                paperPoints[index * 2 + 1] = sheet.top + y * sheet.height() - bend * 61f - slide * 124f - ridge * 39;
                if (revealing) paperPoints[index*2] += ridge*11f*(x-.23f);
                float pressure = 0;
                if (rubbing) {
                    float dx = paperPoints[index*2]-lastX, dy = paperPoints[index*2+1]-lastY;
                    pressure = (float)Math.exp(-dx*dx/2700f - dy*dy/740f);
                    paperPoints[index*2+1] += pressure*6;
                }
                float shine = revealing ? wave*(float)Math.exp(-(front+.07f)*(front+.07f)*250) : 0;
                int light = Math.min(255, Math.round(255f - 47f*bend - 109*ridge + 72*shine - 45*pressure));
                int shading = light << 16 | light << 8 | light;
                paperLight[index] = 0xff000000 | shading;
                if (revealing) {
                    float turn = .70f * y + .15f * (1f - x);
                    int alpha = Math.round(255f * smooth((progress - turn) / .15f));
                    printReveal[index] = alpha << 24 | shading;
                }
            }
        }
        outline.rewind();
        outline.moveTo(paperPoints[0], paperPoints[1]);
        for (int col = 1; col <= PAPER_MESH; col++) addPaperEdge(0, col);
        for (int row = 1; row <= PAPER_MESH; row++) addPaperEdge(row, PAPER_MESH);
        for (int col = PAPER_MESH - 1; col >= 0; col--) addPaperEdge(PAPER_MESH, col);
        for (int row = PAPER_MESH - 1; row > 0; row--) addPaperEdge(row, 0);
        outline.close();
        canvas.save();
        canvas.translate((1-mounted)*(3f + 6f*(wave+wind)), (1-mounted)*(5f + 9f*(wave+wind)));
        paint.setColor(0x42413123);
        canvas.drawPath(outline, paint);
        canvas.restore();
        paint.setAlpha(255);
        canvas.drawBitmapMesh(paper, PAPER_MESH, PAPER_MESH, paperPoints, 0, paperLight, 0, paint);
        if(!revealing && proof!=null)
            canvas.drawBitmapMesh(proof,PAPER_MESH,PAPER_MESH,paperPoints,0,pressureInk,0,paint);
        if (revealing) {
            if (printFace == null) printFace = renderPrint(false);
            canvas.drawBitmapMesh(printFace, PAPER_MESH, PAPER_MESH, paperPoints, 0, printReveal, 0, paint);
            paint.setColor(((int) (155 * wave + 110 * wind) << 24) | 0xffe5bd);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.3f);
            canvas.drawPath(outline, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    private void addPaperEdge(int row, int col) {
        int index = 2 * (row * (PAPER_MESH + 1) + col);
        outline.lineTo(paperPoints[index], paperPoints[index + 1]);
    }

    private static float smooth(float value) {
        float t = Math.max(0f, Math.min(1f, value));
        return t * t * (3f - 2f * t);
    }

    private float scale() {
        return Math.min(getWidth() / (float) WIDTH, getHeight() / (float) HEIGHT);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        boolean consumed = super.dispatchTouchEvent(event);
        atmosphere.follow(this, event, consumed);
        return consumed;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float scale = scale();
        if (scale <= 0f) return false;
        float x = (event.getX() - (getWidth() - WIDTH * scale) / 2f) / scale;
        float y = (event.getY() - (getHeight() - HEIGHT * scale) / 2f) / scale;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) atmosphere.react(event.getX(), event.getY());
        if(stage==Stage.RESULT && transition==1 && stamp==1 && !seal.isEmpty()) {
            if(action==MotionEvent.ACTION_DOWN) dragSeal=Math.hypot(x-sealX,y-sealY)<44;
            if(!dragSeal)return false;
            if(action==MotionEvent.ACTION_MOVE) {
                sealX=Math.max(sheet.left+26,Math.min(sheet.right-26,x));
                sealY=Math.max(sheet.top+26,Math.min(sheet.bottom-26,y));
                invalidate();
            } else if(action!=MotionEvent.ACTION_DOWN)dragSeal=false;
            return true;
        }
        if (stage == Stage.COVERED && transition == 1f && revealListener != null) {
            return liftPaper(action, x, y);
        }
        if (stage == Stage.COMPOSE && swapListener != null) return moveType(action, x, y, scale);
        if (stage != Stage.INK || listener == null || automatic) return false;
        switch (action) {
            case MotionEvent.ACTION_DOWN -> {
                if (!tray.contains(x, y)) return false;
                brushing = true;
                lastX = x;
                lastY = y;
                trailPoint();
                inkAt(x, y, .24f);
            }
            case MotionEvent.ACTION_MOVE -> {
                if (!brushing) return false;
                float dx = x - lastX;
                brushTilt = Math.max(-28, Math.min(28, .8f * dx));
                float dy = y - lastY;
                float distance = (float) Math.hypot(dx, dy);
                int steps = Math.max(1, (int) Math.ceil(distance / 9f));
                for (int step = 1; step <= steps; step++) {
                    float fraction = step / (float) steps;
                    inkAt(lastX + dx * fraction, lastY + dy * fraction, distance / steps * .009f);
                }
                lastX = x;
                lastY = y;
                trailPoint();
            }
            case MotionEvent.ACTION_UP -> {
                if (brushing) performClick();
                brushing = false;
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> brushing = false;
            default -> { }
        }
        invalidate();
        return true;
    }

    private boolean liftPaper(int action, float x, float y) {
        switch (action) {
            case MotionEvent.ACTION_DOWN -> {
                if (!sheet.contains(x, y)) return false;
                if (x < sheet.centerX() || y > sheet.centerY()) {
                    rubbing = true;
                    lastX = x;
                    lastY = y;
                    return true;
                }
                gripX = x;
                gripY = y;
                lift = 0f;
                lifting = true;
            }
            case MotionEvent.ACTION_MOVE -> {
                if (rubbing) {
                    float travel = (float) Math.hypot(lastX-x, lastY-y);
                    if (travel > 1) CraftFeedback.play(this, CraftFeedback.BRUSH);
                    for (int i=0; i<letters.size(); i++) {
                        placeTile(i);
                        if (ink[i] > 0 && Math.abs(tile.centerX()-x) < 67 && Math.abs(tile.centerY()-y) < 43)
                            ink[i] = Math.min(1.45f, ink[i] + travel * .004f);
                    }
                    lastX = x;
                    lastY = y;
                    printFace = null;
                    rub(x,y);
                    return true;
                }
                if (!lifting) return false;
                lift = Math.max(0f, Math.min(.94f, ((x - gripX) + (gripY - y)) / 142f));
            }
            case MotionEvent.ACTION_UP -> {
                if (rubbing) {
                    rubbing = false;
                    return true;
                }
                if (!lifting) return false;
                lifting = false;
                if (lift > .18f) {
                    performClick();
                    revealListener.accept(lift);
                }
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> lifting = rubbing = false;
            default -> { }
        }
        invalidate();
        return true;
    }

    private boolean moveType(int action, float x, float y, float scale) {
        switch (action) {
            case MotionEvent.ACTION_DOWN -> {
                pressedSlot = occupiedSlot(x, y);
                if (pressedSlot < 0) return false;
                startX = x;
                startY = y;
            }
            case MotionEvent.ACTION_MOVE -> {
                if (pressedSlot < 0) return false;
                if (!dragging && Math.hypot(x - startX, y - startY) * scale > touchSlop) {
                    dragging = true;
                    selectedSlot = -1;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
                dragX = x;
                dragY = y;
                targetSlot = occupiedSlot(x, y);
            }
            case MotionEvent.ACTION_UP -> {
                if (pressedSlot < 0) return false;
                if (dragging) {
                    int destination = occupiedSlot(x, y);
                    if (destination >= 0 && destination != pressedSlot) swap(pressedSlot, destination);
                } else {
                    performClick();
                    if (selectedSlot >= 0 && selectedSlot != pressedSlot) {
                        swap(selectedSlot, pressedSlot);
                    } else {
                        selectedSlot = selectedSlot == pressedSlot ? -1 : pressedSlot;
                    }
                }
                clearDrag();
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> clearDrag();
            default -> { }
        }
        invalidate();
        return true;
    }

    private void swap(int from, int to) {
        selectedSlot = -1;
        impactAt = SystemClock.uptimeMillis();
        impactSlot = to;
        swapListener.swap(from, to);
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    private void clearDrag() {
        pressedSlot = -1;
        targetSlot = -1;
        dragging = false;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void inkAt(float x, float y, float amount) {
        int slot = occupiedSlot(x, y);
        if (slot >= 0) listener.brush(slot, amount);
    }

    private int occupiedSlot(float x, float y) {
        for (int i = 0; i < letters.size(); i++) {
            placeTile(i);
            if (tile.contains(x, y)) return i;
        }
        return -1;
    }

    private static int blend(int from, int to, float fraction) {
        fraction = Math.min(1f, fraction);
        return Color.rgb(Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * fraction),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * fraction),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * fraction));
    }

    private Bitmap loadStock(int resource, float r, float g, float b,
                             float redBias, float greenBias, float blueBias) {
        Bitmap sample = BitmapFactory.decodeResource(getResources(), resource);
        Bitmap stock = Bitmap.createBitmap(sample.getWidth(), sample.getHeight(), Bitmap.Config.ARGB_8888);
        Paint tint = new Paint();
        tint.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                .30f * r, .59f * r, .11f * r, 0f, redBias,
                .30f * g, .59f * g, .11f * g, 0f, greenBias,
                .30f * b, .59f * b, .11f * b, 0f, blueBias,
                0f, 0f, 0f, 1f, 0f
        })));
        new Canvas(stock).drawBitmap(sample, 0, 0, tint);
        sample.recycle();
        return stock;
    }

    private static Bitmap makeInkGrain() {
        int[] pixels = new int[720 * 960];
        Random random = new Random(149);
        for (int i = 0; i < pixels.length; i++) {
            int alpha = random.nextInt(19);
            pixels[i] = (alpha == 0 ? 105 : alpha) << 24;
        }
        return Bitmap.createBitmap(pixels, 720, 960, Bitmap.Config.ARGB_8888);
    }
}
