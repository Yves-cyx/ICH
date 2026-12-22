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
    static final int CAPACITY = 8;
    private static final int ROWS = 4;
    private static final int WIDTH = 360;
    private static final int HEIGHT = 480;
    private static final int PAPER_MESH = 16;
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
    private final Paint cinnabar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String seal = "";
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
        wood = loadStock(R.drawable.craft_type_wood, .97f, .81f, .63f, -20f, -22f, -23f);
        paper = loadStock(R.drawable.craft_type_paper, .28f, .28f, .29f, 194f, 183f, 164f);
        atmosphere = new WorkshopAtmosphere(context, R.drawable.craft_stage_wood, WorkshopAtmosphere.Scene.TYPE);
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
            insertedAt = SystemClock.uptimeMillis();
        }
        displayedLetters = letters.size();
        this.stage = stage;
        this.letters = letters;
        this.ink = ink;
        this.transition = transition;
        this.lineSlots = lineSlots;
        if (stage != Stage.INK) brushing = automatic = false;
        if (stage != Stage.COVERED) rubbing = false;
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
        if (stage == Stage.RESULT && transition == 1f) {
            drawMovingPaper(canvas, true, 1f);
            sweepPrintLight(canvas);
            if (stamp < 1f) drawStamp(canvas);
        } else {
            if (stage == Stage.RESULT || lifting) {
                float opening = lifting ? lift : transition;
                int layer = canvas.saveLayerAlpha(tray.left - 12, tray.top - 12, tray.right + 12,
                        tray.bottom + 12, Math.round(255f * (1f - smooth((opening - .4f) / .6f))));
                drawTray(canvas);
                canvas.restoreToCount(layer);
                drawMovingPaper(canvas, true, opening);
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
            }
        }
        canvas.restore();
        atmosphere.drawReaction(canvas, getWidth());
    }

    private void drawSun(Canvas canvas) {
        float t = atmosphere.time();
        canvas.save();
        canvas.clipRect(-160, -120, 520, 600);
        canvas.translate(180 + 115 * (float) Math.sin(t * 1.13f), 240);
        canvas.rotate(26 + 6 * (float) Math.cos(t * 1.46f));
        beam.setShader(sun);
        canvas.drawRect(-72, -450, 72, 450, beam);
        beam.setShader(null);
        for (int i = 0; i < 4; i++) {
            canvas.save();
            canvas.translate(82 + i * 61, -80 + (float) Math.sin(t * 2 + i) * 28);
            canvas.rotate(52 + i * 17 + (float) Math.sin(t*1.8 + i) * 11);
            beam.setColor(0x26190b05);
            canvas.drawRect(-2, -20, 2, 260, beam);
            for (int j = 0; j < 6; j++) {
                canvas.save();
                canvas.translate(0, j * 36);
                canvas.rotate((j%2 == 0 ? -1 : 1) * (37 + 14 * (float) Math.sin(t*3 + i + j*.62f)));
                canvas.drawOval(-7, 0, 7, 82, beam);
                canvas.restore();
            }
            canvas.restore();
        }
        canvas.restore();
    }

    private void drawInkPool(Canvas canvas) {
        atmosphere.locate(inkPool, .015f, .032f, .245f, .167f);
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

    Bitmap renderPrint() {
        Bitmap image = Bitmap.createBitmap(720, 960, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        canvas.scale(image.getWidth() / sheet.width(), image.getHeight() / sheet.height());
        canvas.translate(-sheet.left, -sheet.top);
        drawPrint(canvas);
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
        int slots = lineSlots == 0 ? CAPACITY : lineSlots;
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
        float textSize = lineSlots == 0 ? 48f : tile.height() * .86f;
        float baseline = tile.centerY() + (lineSlots == 0 ? 14f : textSize * .30f);
        paint.setTextSize(textSize);
        paint.setColor(0xff593b27);
        drawGlyph(canvas, slot, x - 1.55f, baseline + 1.85f);
        paint.setColor(0xffd8b080);
        drawGlyph(canvas, slot, x + .5f, baseline - .6f);
        paint.setColor(blend(0xffc8a576, 0xff201c18, ink[slot]));
        drawGlyph(canvas, slot, x, baseline);
        if (ink[slot] > 0f) {
            float sheen = .5f + .5f * (float) Math.sin(atmosphere.time() * 3.1f - slot * .54f);
            int slit = canvas.save();
            float y = tile.top + sheen * tile.height();
            canvas.clipRect(tile.left, y - 2.7f, tile.right, y + 2.7f);
            paint.setColor(0xff644736);
            drawGlyph(canvas, slot, x, baseline);
            canvas.restoreToCount(slit);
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
        float top = baseline - size * .80f;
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
        CraftFeedback.play(this, CraftFeedback.BRUSH);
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
        paint.setColor(0xffab6534);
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
        paint.setColor(0xffa06332);
        canvas.drawRoundRect(-28,-32,28,-15,4,4,paint);
        paint.setColor(0xfff2c07c);
        canvas.drawRect(-27,-19,27,-17,paint);
        paint.setColor(0xff6e381c);
        canvas.drawRoundRect(-6,-101,6,-26,6,6,paint);
        paint.setColor(0xffc38852);
        canvas.drawRoundRect(-4,-98,1,-29,3,3,paint);
        canvas.restore();
    }

    private void placeTile(int i) {
        if (lineSlots > 0) {
            float pitch = 290f / lineSlots;
            float top = 98f + i * pitch;
            tile.set(WIDTH / 2f - 37f, top, WIDTH / 2f + 37f, top + pitch - 6f);
            return;
        }
        float left = 88f + i / ROWS * 106f;
        float top = 96f + i % ROWS * 75f;
        tile.set(left, top, left + 78f, top + 62f);
    }

    void setSeal(String value, float t) {
        boolean strikes = stamp < CONTACT && t >= CONTACT && !value.isEmpty();
        if (strikes) CraftFeedback.play(this, CraftFeedback.SEAL);
        if (strikes || t == 0f || !seal.equals(value)) printFace = null;
        seal = value;
        stamp = t;
        invalidate();
    }

    private void drawStamp(Canvas canvas) {
        float lift = 1f - smooth(stamp / CONTACT) + smooth((stamp - .57f) / .43f);
        canvas.save();
        canvas.translate(77,400);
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
        canvas.translate(77,400);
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

    private void drawPrint(Canvas canvas) {
        paint.setAlpha(255);
        canvas.drawBitmap(paper, null, sheet, paint);
        int layer = canvas.saveLayer(sheet, null);
        for (int i = 0; i < letters.size(); i++) {
            if (ink[i] <= 0f) continue;
            placeTile(i);
            float textSize = lineSlots == 0 ? 53f : tile.height() * 1.03f;
            paint.setTextSize(textSize);
            float x = WIDTH - tile.centerX();
            float baseline = tile.centerY() + (lineSlots == 0 ? 16f : textSize * .30f);
            float density = (float) Math.sqrt(Math.min(1, ink[i] / 1.45f));
            paint.setColor(0xff3c3022);
            paint.setAlpha(Math.round(45f * density));
            drawGlyph(canvas, i, x + .6f, baseline + .32f);
            paint.setColor(0xff2b261d);
            paint.setAlpha(Math.round(230 * density));
            drawGlyph(canvas, i, x, baseline);
        }
        imprint(canvas);
        paint.setAlpha(255);
        paint.setXfermode(LIFT_INK);
        canvas.drawBitmap(inkGrain, null, printBounds, paint);
        paint.setXfermode(null);
        canvas.restoreToCount(layer);
    }

    private void drawMovingPaper(Canvas canvas, boolean revealing, float progress) {
        float wave = (float) Math.sin(Math.PI * progress);
        float slide = revealing ? 0f : 1f - progress;
        float wind = !lifting && !rubbing && progress == 1f
                ? .5f + .5f * (float) Math.sin(atmosphere.time() * 2.4f) : 0f;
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
                paperPoints[index * 2 + 1] = sheet.top + y * sheet.height() - bend * 61f - slide * 124f - ridge * 26;
                int light = Math.round(255f - 47f * bend - 58 * ridge);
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
        canvas.translate(3f + 6f * (wave + wind), 5f + 9f * (wave + wind));
        paint.setColor(0x42413123);
        canvas.drawPath(outline, paint);
        canvas.restore();
        paint.setAlpha(255);
        canvas.drawBitmapMesh(paper, PAPER_MESH, PAPER_MESH, paperPoints, 0, paperLight, 0, paint);
        if (revealing) {
            if (printFace == null) printFace = renderPrint();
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
    public boolean onTouchEvent(MotionEvent event) {
        float scale = scale();
        if (scale <= 0f) return false;
        float x = (event.getX() - (getWidth() - WIDTH * scale) / 2f) / scale;
        float y = (event.getY() - (getHeight() - HEIGHT * scale) / 2f) / scale;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) atmosphere.react(event.getX(), event.getY());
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
