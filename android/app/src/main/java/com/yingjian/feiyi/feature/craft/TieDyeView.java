package com.yingjian.feiyi.feature.craft;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.os.SystemClock;
import com.yingjian.feiyi.R;

import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.List;

public final class TieDyeView extends View {
    private static final int MESH = 36;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF cloth = new RectF();
    private final RectF basin = new RectF();
    private final RectF gatheredBounds = new RectF(-2.95f, -3.25f, 2.95f, 2.65f);
    private final float[] vertices = new float[(MESH + 1) * (MESH + 1) * 2];
    private final int[] shading = new int[(MESH + 1) * (MESH + 1)];
    private final int[] revealColors = new int[shading.length];
    private final int[] wetColors = new int[shading.length];
    private final float[] point = new float[2];
    private final DyeCloth material;
    private final Bitmap naturalCloth;
    private final Bitmap wetCloth;
    private final WorkshopAtmosphere atmosphere;
    private final Path cord = new Path();
    private final Path edge = new Path();
    private final Path surface = new Path();
    private final Path waterLine = new Path();
    private long splashAt;
    private float splashX;
    private float splashY;
    private float gathered, deepest, waterY, startY, dragOrigin, grabX, grabY;
    private float previousDepth;
    final DyeExposure exposure = new DyeExposure();
    private long lastSoak;
    private boolean flat;
    private float breeze;
    private final Path rope = new Path();
    private boolean pulling;
    private DipListener dipListener;
    interface DipListener { void change(float depth, boolean finished); }
    void setDipListener(DipListener listener) { dipListener = listener; }

    private List<DyeCloth.Knot> knots = Collections.emptyList();
    private int tied;
    private int releasingKnot = -1;
    private float release = 1f;
    private float drape;
    private float swayX;
    private float swayY;
    private float immersion;
    private Bitmap dyed;
    private boolean dipping;
    private boolean colored;
    private boolean editable;
    private int downKnot = -1;
    private boolean touching;
    private DyeCloth.Knot movingKnot;
    private OnClothGesture listener;

    interface OnClothGesture {
        void finish(int knotIndex, float x, float y);
    }

    public TieDyeView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        material = new DyeCloth(getResources());
        naturalCloth = material.render(Collections.emptyList());
        wetCloth = material.renderWetCloth();
        atmosphere = new WorkshopAtmosphere(context, R.drawable.craft_stage_dye, WorkshopAtmosphere.Scene.DYE);
        setFocusable(true);
    }

    DyeCloth clothMaterial() {
        return material;
    }

    void setListener(OnClothGesture listener) {
        this.listener = listener;
    }

    void setCloth(List<DyeCloth.Knot> knots, int tied, @Nullable Bitmap dyed,
                  float immersion, int releasingKnot, float release,
                  boolean dipping, boolean colored, boolean editable, float gathered, float deepest) {
        if (!dipping && !colored) {
            exposure.restore(null);
            flat = false;
        }
        accountForSoak();
        this.gathered = gathered;
        this.deepest = deepest;
        if (!dipping || !editable) pulling = false;
        this.knots = knots;
        this.tied = tied;
        this.dyed = dyed;
        this.immersion = immersion;
        this.releasingKnot = releasingKnot;
        this.release = release;
        this.dipping = dipping;
        this.colored = colored;
        this.editable = editable;
        invalidate();
    }

    private void accountForSoak() {
        long now = SystemClock.uptimeMillis();
        if (dipping && immersion > 0 && lastSoak > 0 && hasWindowFocus()) {
            exposure.soak(immersion, Math.min(.3f, (now - lastSoak) * .001f));
        }
        lastSoak = now;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        atmosphere.draw(canvas, this, dipping ? .9f : .32f);
        float fullCloth = Math.min(getWidth() * .92f, getHeight() * .86f);
        float display = colored && tied == 0 ? release : 0f;
        accountForSoak();
        breeze = flat ? 0 : smooth((display - .48f) / .52f);
        float size = fullCloth * (.81f + .19f * smooth(display) - .11f * breeze);
        float t = atmosphere.time();
        float depth = dipping ? immersion : 0;
        float center = getWidth() * .5f;
        float timeWave = (float) Math.sin(t * 2.6);
        swayX = flat ? 0 : timeWave * .048f;
        swayY = flat ? 0 : (float) Math.sin(t * 3.2) * .035f;
        atmosphere.locate(basin, .072f, .185f, .917f, .776f);
        waterY = getHeight() * .535f;
        float ties = (Integer.bitCount(tied) + knotTension(releasingKnot)) / Math.max(1, knots.size());
        float hang = tied == 0 ? knotTension(releasingKnot) : .85f + .15f * ties;
        float wet = colored ? 1 : smooth(deepest * 4);
        drape = Math.max(gathered, hang * wet);
        float width = size * (1f - .15f * ties - .29f * drape - .14f * depth);
        float height = size * (1f - .15f * ties - .07f * drape);
        float cy = getHeight() * (.61f - .15f * wet + .04f * smooth(display));
        // Leave room above the water for the raised cloth on short screens.
        float suspendedHeight = Math.min(height, getHeight() * .416f);
        height += (suspendedHeight - height) * gathered;
        // Lift the bundle clear of the vat before contact. The front water line stays fixed.
        float suspended = waterY - height * .69f + depth * height * 1.05f;
        cy += (suspended - cy) * gathered;
        float cx = center + width * .047f * timeWave * drape;
        cloth.set(cx - width / 2, cy - height / 2, cx + width / 2, cy + height / 2);
        if (depth > previousDepth + .012f && SystemClock.uptimeMillis() - splashAt > 270) {
            splashAt = SystemClock.uptimeMillis();
            splashX = cx;
            splashY = waterY;
        }
        previousDepth = depth;
        if (breeze < 1) drawWater(canvas, t, depth, false);
        if (breeze > 0) {
            atmosphere.outlook(canvas, getWidth(), getHeight(), breeze);
            rope.rewind();
            rope.moveTo(0,cloth.top - size*.055f);
            rope.quadTo(center,cloth.top + size*.09f,getWidth(),cloth.top - size*.055f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(((int)(255*breeze)<<24) | 0x694423);
            paint.setStrokeWidth(size*.009f);
            canvas.drawPath(rope,paint);
            paint.setStyle(Paint.Style.FILL);
        }
        drawCloth(canvas);
        if (breeze > 0) {
            for(int i=0;i<2;i++) {
                project(i == 0 ? .09f : .91f,0);
                canvas.save();
                canvas.translate(point[0],point[1]);
                canvas.rotate(i == 0 ? -8 : 8);
                canvas.scale(size,size);
                int opacity = (int)(breeze*255)<<24;
                paint.setColor(opacity | 0x704325);
                canvas.drawRoundRect(-.014f,-.061f,.014f,.05f,.005f,.005f,paint);
                paint.setColor(opacity | 0xe0aa6d);
                canvas.drawRoundRect(-.014f,-.061f,.009f,.045f,.005f,.005f,paint);
                paint.setColor(opacity | 0x614124);
                canvas.drawCircle(-.002f,-.014f,.006f,paint);
                canvas.restore();
            }
        }
        if (depth > .005f) drawWater(canvas, t, depth, true);
        if (dipping || (colored && tied != 0)) drawDroplets(canvas, t);
        atmosphere.drawReaction(canvas, getWidth());
    }

    private void drawWater(Canvas canvas, float t, float depth, boolean front) {
        canvas.save();
        surface.rewind();
        surface.addOval(basin, Path.Direction.CW);
        canvas.clipPath(surface);
        float w = basin.width(), h = basin.height();
        float x = basin.centerX(), y = basin.centerY();
        if (front) {
            waterLine.rewind();
            for (int i = 0; i <= 48; i++) {
                float dy = (float) (Math.sin(i * .61 - t * 5) * .008 + Math.cos(i * 1.3 + t * 4) * .004);
                float px = basin.left + w * i / 48f;
                if (i == 0) waterLine.moveTo(px, waterY);
                else waterLine.lineTo(px, waterY + h * dy);
            }
            waterLine.lineTo(basin.right, basin.bottom);
            waterLine.lineTo(basin.left, basin.bottom);
            waterLine.close();
            canvas.clipPath(waterLine);
            paint.setColor((int) (205 * smooth(depth * 6)) << 24 | 0x052449);
            canvas.drawPaint(paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(w * .007f);
            paint.setColor(0xb4c0f4ff);
            canvas.drawPath(waterLine, paint);
        }
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 74; i++) {
            float phase = t * (1.3f + i % 6 * .18f) + i * 7.2f;
            float wave = (float) Math.sin(phase);
            float u = ((i * 31) % 73) / 73f - .5f;
            float v = ((i * 53) % 71) / 71f - .5f;
            float px = x + w * (u + .08f * wave);
            float py = y + h * (v + .022f * (float) Math.cos(phase));
            float len = w * (.015f + .036f * (1 + wave));
            paint.setColor(((int) (68 + 54 * wave) << 24) | (i % 5 == 0 ? 0xd4ffff : 0x36a5dc));
            paint.setStrokeWidth(w * (.001f + .0013f * (i % 4)));
            waterLine.rewind();
            waterLine.moveTo(px - len, py);
            waterLine.quadTo(px, py + h * .022f * wave, px + len, py);
            canvas.drawPath(waterLine, paint);
        }
        for (int i = 0; i < 9; i++) {
            float f = (t * .53f + i / 9f) % 1f;
            float r = (.09f + .47f * f) * w;
            float ry = r * (front ? .32f : .62f);
            float py = front ? waterY : y;
            float px = x + w * .025f * (float) Math.sin(t * 3 + i);
            paint.setStrokeWidth(w * (.002f + .004f * depth) * (1.3f - f));
            paint.setColor(((int) ((front ? 210 : 118) * Math.sin(Math.PI * f)) << 24) | 0x99eaff);
            canvas.drawArc(px-r, py-ry, px+r, py+ry, i * 121 + t * 54, 125, false, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        canvas.restore();
    }

    private void drawDroplets(Canvas canvas, float time) {
        float age = (SystemClock.uptimeMillis() - splashAt) / 680f;
        if (age < 1) {
            for (int i = 0; i < 32; i++) {
                float x = splashX + getWidth() * (.07f + (.12f + (i % 7) * .031f) * age) * (i%2 == 0 ? -1 : 1);
                float y = splashY - getHeight() * (.32f + i % 9 * .054f) * age * (1 - age);
                paint.setColor(((int) (245 * (1 - age)) << 24) | 0xb9f3ff);
                float r = getWidth() * (.002f + .0011f * (i % 5));
                canvas.drawOval(x-r, y-r*1.6f, x+r, y+r*1.6f, paint);
            }
        }
        if (deepest < .1f || immersion > .11f) return;
        for (int i = 0; i < 6; i++) {
            project(.09f + .16f * i, 1);
            float f = (time * 1.33f + i * .41f) % 1;
            float y = point[1] + getHeight() * .21f * f * f;
            float r = getWidth() * .0045f;
            paint.setColor(((int) (244 * (1 - f)) << 24) | 0x81daf9);
            canvas.drawOval(point[0]-r, y-r, point[0]+r, y+r*(2+4*f), paint);
        }
    }

    private void drawCloth(Canvas canvas) {
        if (cloth.isEmpty()) return;
        fillMesh();
        traceEdge();
        for (int spread = 5; spread >= 1; spread--) {
            canvas.save();
            canvas.translate(spread * .70f, 2 + spread * .95f);
            paint.setColor((7 + (5 - spread) * 2) << 24 | 0x5a4733);
            canvas.drawPath(edge, paint);
            canvas.restore();
        }
        paint.setAlpha(255);
        boolean fullyOpen = colored && tied == 0 && releasingKnot < 0 && dyed != null;
        Bitmap base = fullyOpen ? dyed : naturalCloth;
        canvas.drawBitmapMesh(base, MESH, MESH, vertices, 0, shading, 0, paint);
        if ((dipping || colored) && !fullyOpen) {
            canvas.drawBitmapMesh(wetCloth, MESH, MESH, vertices, 0, wetColors, 0, paint);
        }
        if (colored && !fullyOpen && dyed != null) {
            canvas.drawBitmapMesh(dyed, MESH, MESH, vertices, 0, revealColors, 0, paint);
        }
        for (int i = 0; i < knots.size(); i++) {
            float strength = knotTension(i);
            if (strength > 0f) drawCord(canvas, visibleKnot(i), strength);
        }
    }

    private void fillMesh() {
        int index = 0;
        for (int row = 0; row <= MESH; row++) {
            float y = row / (float) MESH;
            for (int col = 0; col <= MESH; col++) {
                float x = col / (float) MESH;
                project(x, y);
                int vertex = index / 2;
                vertices[index++] = point[0];
                vertices[index++] = point[1];
                float folds = (float) (.58 * Math.sin(x * 29 + y * 4 + .8 * Math.sin(y * 6))
                        + .42 * Math.cos(x * 53 - y * 6));
                float opening = foldOpening(x, y);
                int light = (int) (255f - drape * (30f + folds * 29f) * (1f - .63f * opening));
                float fold = (float) Math.sin(x * 16f + y * 5f - atmosphere.time() * 3.2f);
                light -= (int) ((1 + fold) * (9 + 12 * drape) * (1 - (colored && tied == 0 ? release : 0)));
                light -= (int) (breeze * (1 + fold) * (6 + 10*y));
                int rgb = light << 16 | light << 8 | light;
                shading[vertex] = 0xff000000 | rgb;
                if (dipping || colored) {
                    wetColors[vertex] = Math.round(255f * DyeCloth.penetration(x, y, deepest) * exposure.strength(y)) << 24 | rgb;
                }
                if (colored) revealColors[vertex] = Math.round(255 * revealAt(x, y)) << 24 | rgb;
            }
        }
    }

    // Use the same warp for the mesh, the cords and hit testing.
    private void project(float x, float y) {
        float dx = 0f;
        float dy = 0f;
        for (int i = 0; i < knots.size(); i++) {
            DyeCloth.Knot knot = visibleKnot(i);
            float across = x - knot.x();
            float down = y - knot.y();
            float distance = across * across + down * down;
            float influence = 1f - distance / .068f;
            if (influence <= 0f) continue;
            float tension = 1f - localRelease(i, distance);
            float squeeze = influence * influence * tension * (knot.wide() ? .54f : .40f);
            float spring = i == releasingKnot
                    ? influence * (1f - tension) * tension * .72f * drape : 0f;
            dx += across * (spring - squeeze);
            dy += down * (spring - squeeze);
        }
        if (touching && !colored) {
            float u = x - grabX, v = y - grabY;
            float pinch = .42f * smooth(1f - (u * u + v * v) / .085f);
            dx -= u * pinch;
            dy -= (v + .115f) * pinch;
        }
        float fromCenter = x - .5f;
        float tapered = fromCenter * (1f - drape * (.34f * (1f - y) + .07f
                * (float) Math.sin(y * 8 + x * 2)));
        float twist = drape * (.068f * (2f * y - 1f) + .033f * (float) Math.sin(y * 7));
        float hem = (float) ((.010 + .011 * y) * Math.sin(x * 15 + y * 3)
                + (.004 + .004 * y) * Math.sin(x * 26 - y * 4));
        float freeEdge = 1f - (float) Math.sin(Math.PI * x) * (float) Math.sin(Math.PI * y);
        float sag = drape * (.17f * (1f - 4f * fromCenter * fromCenter) * (.38f + .62f * y)
                + (1f - y) * fromCenter * .07f + hem) + swayY * y * freeEdge;
        point[0] = cloth.left + (.5f + tapered + twist + dx + swayX * y * freeEdge) * cloth.width();
        float flutter = (float) Math.sin(atmosphere.time() * 3.2f - x * 7 + 2 * y);
        float lift = flat ? 0 : freeEdge * .028f * flutter;
        if (breeze > 0) {
            float gust = (float) Math.sin(atmosphere.time()*2.4f - 3*y);
            point[0] += breeze * cloth.width() * y * (.043f * gust + .019f * flutter);
            lift += breeze * ((.024f - .22f*fromCenter*fromCenter) * (1-y)
                    + .046f * y * flutter - lift*(1-y));
        }
        point[1] = cloth.top + (y + sag + dy + lift) * cloth.height();
    }

    private float knotTension(int index) {
        if (index < 0) return 0f;
        return (tied & 1 << index) != 0 ? 1f : index == releasingKnot ? 1f - release : 0f;
    }

    private float localRelease(int index, float squaredDistance) {
        if (index != releasingKnot) return 1f - knotTension(index);
        float delay = Math.min(.52f, squaredDistance * 8f);
        return smooth((release - delay) / (1f - delay));
    }

    private float foldOpening(float x, float y) {
        if (drape == 0f) return 0f;
        float opened = 0f;
        for (int i = 0; i < knots.size(); i++) {
            if ((tied & 1 << i) != 0) continue;
            DyeCloth.Knot knot = knots.get(i);
            float dx = x - knot.x();
            float dy = y - knot.y();
            float distance = dx * dx + dy * dy;
            opened = Math.max(opened, localRelease(i, distance) * (1f - smooth(distance / .075f)));
        }
        return opened;
    }

    private float revealAt(float x, float y) {
        float revealed = tied == 0 ? release : 0f;
        if (revealed >= 1f) return 1f;
        for (int i = 0; i < knots.size(); i++) {
            if ((tied & 1 << i) != 0) continue;
            DyeCloth.Knot knot = knots.get(i);
            float across = x - knot.x();
            float down = y - knot.y();
            float distance = across * across + down * down;
            float loose = localRelease(i, distance);
            float limit = knot.radius() * (1.1f + 1.16f * loose);
            if (distance >= limit * limit) continue;
            float rim = 1f - smooth(((float) Math.sqrt(distance) / limit - .72f) / .28f);
            revealed = Math.max(revealed, loose * rim);
        }
        return revealed;
    }

    private void traceEdge() {
        edge.rewind();
        edge.moveTo(vertices[0], vertices[1]);
        for (int col = 1; col <= MESH; col++) addEdgePoint(0, col);
        for (int row = 1; row <= MESH; row++) addEdgePoint(row, MESH);
        for (int col = MESH - 1; col >= 0; col--) addEdgePoint(MESH, col);
        for (int row = MESH - 1; row > 0; row--) addEdgePoint(row, 0);
        edge.close();
    }

    private void addEdgePoint(int row, int col) {
        int index = 2 * (row * (MESH + 1) + col);
        edge.lineTo(vertices[index], vertices[index + 1]);
    }

    private static float smooth(float fraction) {
        float t = Math.max(0f, Math.min(1f, fraction));
        return t * t * (3f - 2f * t);
    }

    private DyeCloth.Knot visibleKnot(int index) {
        return index == downKnot && movingKnot != null ? movingKnot : knots.get(index);
    }

    private void drawCord(Canvas canvas, DyeCloth.Knot knot, float strength) {
        float size = cloth.width() * (knot.wide() ? .039f : .030f);
        project(knot.x(), knot.y());
        canvas.save();
        canvas.clipPath(edge);
        canvas.translate(point[0], point[1]);
        canvas.scale(size, size);
        canvas.rotate((knot.x() - knot.y()) * 37f);
        int opacity = Math.round(255f * strength);
        paint.setAlpha(opacity);
        boolean wet = DyeCloth.penetration(knot.x(), knot.y(), deepest) > .45f;
        canvas.drawBitmap(wet ? material.wetGather : material.dryGather, null, gatheredBounds, paint);
        int rope = canvas.saveLayerAlpha(-2f, -2f, 2f, 2f, opacity);
        paint.setColor(wet ? 0x6d122a40 : 0x58785c3b);
        canvas.drawOval(-.94f, -.38f, .92f, .45f, paint);
        cord.reset();
        cord.moveTo(-1.11f, .80f);
        cord.cubicTo(-.73f, .79f, -.39f, .02f, -.03f, .15f);
        cord.cubicTo(.43f, .33f, .99f, .28f, .81f, -.18f);
        cord.cubicTo(.61f, -.59f, -.93f, -.69f, -.84f, -.06f);
        cord.cubicTo(-.77f, .40f, -.11f, .32f, .14f, .13f);
        cord.cubicTo(.54f, -.13f, .60f, .62f, 1.25f, .54f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(.24f);
        paint.setColor(0xff67543d);
        canvas.drawPath(cord, paint);
        canvas.translate(-.025f, -.035f);
        paint.setStrokeWidth(.106f);
        paint.setColor(wet ? 0xffbca98a : 0xffd9c5a4);
        canvas.drawPath(cord, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(wet ? 0xffa18b6d : 0xffbca785);
        canvas.drawOval(-.12f, .04f, .24f, .29f, paint);
        canvas.restoreToCount(rope);
        canvas.restore();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (colored && tied == 0 && release == 1f && dyed != null) {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                flat = !flat;
                performClick();
                CraftFeedback.play(this, CraftFeedback.PAPER);
            }
            return true;
        }
        if (!editable || listener == null || cloth.isEmpty()) return false;
        if (dipping) return dipGesture(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                downKnot = hit(event.getX(), event.getY());
                touching = colored ? downKnot >= 0 : cloth.contains(event.getX(), event.getY());
                if (!touching) return false;
                atmosphere.react(event.getX(), event.getY());
                grabX = (event.getX() - cloth.left) / cloth.width();
                grabY = (event.getY() - cloth.top) / cloth.height();
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                if (!touching) return false;
                touching = false;
                movingKnot = null;
                invalidate();
                performClick();
                listener.finish(downKnot, (event.getX() - cloth.left) / cloth.width(),
                        (event.getY() - cloth.top) / cloth.height());
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                grabX = (event.getX() - cloth.left) / cloth.width();
                grabY = (event.getY() - cloth.top) / cloth.height();
                if (touching && downKnot >= 0 && !colored) {
                    float x = (event.getX() - cloth.left) / cloth.width();
                    float y = (event.getY() - cloth.top) / cloth.height();
                    movingKnot = new DyeCloth.Knot(
                            Math.max(DyeCloth.KNOT_MARGIN, Math.min(1f - DyeCloth.KNOT_MARGIN, x)),
                            Math.max(DyeCloth.KNOT_MARGIN, Math.min(1f - DyeCloth.KNOT_MARGIN, y)),
                            knots.get(downKnot).wide());
                    invalidate();
                }
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                touching = false;
                movingKnot = null;
                invalidate();
            }
            default -> { }
        }
        return true;
    }

    private boolean dipGesture(MotionEvent event) {
        if (dipListener == null) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (event.getX() < cloth.left - 48 || event.getX() > cloth.right + 48
                    || event.getY() > cloth.bottom + cloth.height() * .25f) return false;
            pulling = true;
            startY = event.getY();
            dragOrigin = immersion;
            getParent().requestDisallowInterceptTouchEvent(true);
        } else if (pulling && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_MOVE)) {
            float depth = Math.max(0, Math.min(1, dragOrigin + (event.getY() - startY) / (cloth.height() * 1.05f)));
            pulling = action == MotionEvent.ACTION_MOVE;
            dipListener.change(depth, !pulling);
        } else if (pulling && (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN)) {
            pulling = false;
            dipListener.change(immersion, true);
        }
        return true;
    }

    private int hit(float x, float y) {
        int closest = -1;
        float touchRadius = Math.max(getResources().getDisplayMetrics().density * 22f, cloth.width() * .09f);
        float smallest = touchRadius * touchRadius;
        for (int i = 0; i < knots.size(); i++) {
            if ((tied & 1 << i) == 0) continue;
            DyeCloth.Knot knot = knots.get(i);
            project(knot.x(), knot.y());
            float dx = x - point[0];
            float dy = y - point[1];
            float distance = dx * dx + dy * dy;
            if (distance < smallest) {
                closest = i;
                smallest = distance;
            }
        }
        return closest;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
