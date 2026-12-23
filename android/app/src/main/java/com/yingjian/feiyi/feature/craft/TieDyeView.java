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
    private final IndigoVat vat;
    private float startX, dragDistance, driftTarget, drift, driftSpeed, hemLag, hemSpeed;
    private float lastFrame;
    private boolean stirring;
    private float stirX, stirY;
    private float gathered, deepest, waterY, startY, dragOrigin, grabX, grabY;
    private float previousDepth;
    final DyeExposure exposure = new DyeExposure();
    private long lastSoak;
    private boolean flat, hangingDrag, hangingTouch;
    private float flatBlend;
    private final HangingCloth hanging = new HangingCloth();
    private float breeze;
    private boolean pulling;
    private DipListener dipListener;
    interface DipListener { void change(float depth, boolean finished); }
    void setDipListener(DipListener listener) { dipListener = listener; }

    private List<DyeCloth.Knot> knots = Collections.emptyList();
    private java.util.BitSet tied = new java.util.BitSet();
    boolean movedKnot;
    java.util.function.IntConsumer onRemove;
    private float pressX,pressY;
    private final Runnable removeHeld = this::removeHeld;

    private void removeHeld() {
        if(!touching || movedKnot || downKnot<0 || !editable || dipping || colored || onRemove==null)return;
        touching=false;
        movingKnot=null;
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        CraftFeedback.play(this,CraftFeedback.CLOTH);
        onRemove.accept(downKnot);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(removeHeld);
        super.onDetachedFromWindow();
    }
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
        vat = new IndigoVat(getResources());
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

    void setCloth(List<DyeCloth.Knot> knots, java.util.BitSet tied, @Nullable Bitmap dyed,
                  float immersion, int releasingKnot, float release,
                  boolean dipping, boolean colored, boolean editable, float gathered, float deepest) {
        accountForSoak();
        if (!dipping && !colored) {
            exposure.restore(null);
            flat = hangingDrag = hangingTouch = false;
            flatBlend = 0;
            hanging.reset();
        }
        this.gathered = gathered;
        this.deepest = deepest;
        if (!dipping || !editable) pulling = stirring = false;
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
        float display = colored && tied.isEmpty() ? release : 0f;
        accountForSoak();
        float dt = Math.min(.066f, Math.max(0, atmosphere.time()-lastFrame));
        flatBlend = Math.min(1f, Math.max(0f, flatBlend + (flat ? 1 : -1) * dt * 2.6f));
        breeze = (1 - smooth(flatBlend)) * smooth((display - .33f) / .67f);
        if (breeze > 0) hanging.advance(atmosphere.time(),dt);
        float size = fullCloth * (.81f + .19f * smooth(display) - .11f * breeze
                + .10f*(float)Math.sin(display*Math.PI));
        float t = atmosphere.time();
        float depth = dipping ? immersion : 0;
        float center = getWidth() * .5f;
        float timeWave = (float) Math.sin(t * 2.6);
        swayX = display == 1 ? 0 : timeWave * .048f;
        swayY = display == 1 ? 0 : (float) Math.sin(t * 3.2) * .035f;
        atmosphere.locate(basin, .046f, .187f, .897f, .755f);
        waterY = getHeight() * .535f;
        float ties = (tied.cardinality() + knotTension(releasingKnot)) / Math.max(1, knots.size());
        float hang = tied.isEmpty() ? knotTension(releasingKnot) : .85f + .15f * ties;
        float wet = colored ? 1 : smooth(deepest * 4);
        drape = Math.max(gathered, hang * wet);
        float width = size * (1f - .15f * ties - .29f * drape - .14f * depth);
        float height = size * (1f - .15f * ties - .07f * drape);
        float cy = getHeight() * (.61f - .15f * wet + .04f * smooth(display));
        // Leave room above the water for the raised cloth on short screens.
        float suspendedHeight = Math.min(height, getHeight() * .416f);
        height += (suspendedHeight - height) * gathered;
        // Lift the bundle clear of the vat before contact. The front water line stays fixed.
        float suspended = waterY - height * (.674f - depth * 1.16f);
        cy += (suspended - cy) * gathered;
        advanceCloth(t, depth);
        float cx = center + width * .047f * timeWave * drape + drift * getWidth() * gathered;
        cloth.set(cx - width / 2, cy - height / 2, cx + width / 2, cy + height / 2);
        if (breeze < 1) {
            vat.advance(basin, t, cx, waterY, width, depth);
            vat.background(canvas);
        }
        if (breeze > 0) {
            atmosphere.outlook(canvas, getWidth(), getHeight(), breeze);
            atmosphere.objects.rail(canvas,true,center,cloth.top-size*.024f,
                    Math.min(getWidth()*.97f, size*1.15f), Math.round(255*breeze));
        }
        drawCloth(canvas);
        if (breeze > 0) {
            for(int i=0;i<2;i++) {
                project(i == 0 ? 1/12f : 11/12f,0);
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
        if (depth > .005f) vat.submerge(canvas, edge, depth, t);
        if (dipping && deepest >= .15f && depth < .12f && gathered > .80f) {
            project(.5f + .39f*(float)Math.sin(t*21), 1);
            vat.drip(point[0], point[1]);
        }
        if (breeze < 1) vat.sprayLayer(canvas);
        lighting.reveal(canvas,this,display,t);
        flight.drops(canvas, cloth, display);
        if (breeze > 0) {
            canvas.save();
            canvas.clipPath(edge);
            float leafSize=cloth.width()*.047f;
            paint.setColor((int)(42*breeze)<<24 | 0x081429);
            for (int i=0;i<24;i++){
                float x=cloth.left+cloth.width()*(.12f+(i%5)*.056f+.067f*(float)Math.sin(t*1.6+i*.73));
                float y=cloth.top+cloth.height()*(.023f*i+.036f*(float)Math.cos(t*1.8+i*.4));
                canvas.save();canvas.rotate(-54+i*71+12*(float)Math.sin(t+i),x,y);
                canvas.drawOval(x-leafSize,y-leafSize*.26f,x+leafSize,y+leafSize*.26f,paint);
                canvas.restore();
            }
            paint.setAlpha(255);
            canvas.restore();
            atmosphere.foreground(canvas, getWidth(),getHeight(),breeze);
        }
        if (colored && touching && movedKnot && downKnot>=0 && downKnot<knots.size() && tied.get(downKnot))
            pullThread(canvas,knots.get(downKnot),t);
        atmosphere.drawReaction(canvas, getWidth());
    }

    // One damped spring at the grip and another at the wet hem. Integrate in small
    // steps so a dropped frame cannot fling the cloth outside the vat.
    private void advanceCloth(float time, float depth) {
        float elapsed = Math.max(.001f, Math.min(.08f, time - lastFrame));
        lastFrame = time;
        float velocity = Math.max(-3, Math.min(3, (depth - previousDepth) / elapsed));
        previousDepth = depth;
        if (!pulling) driftTarget = 0;
        while (elapsed > 0) {
            float dt = Math.min(elapsed, .008f);
            driftSpeed += ((driftTarget - drift)*215 - driftSpeed*22)*dt;
            drift += driftSpeed*dt;
            hemSpeed += ((-velocity*.040f - hemLag)*165 - hemSpeed*14)*dt;
            hemLag += hemSpeed*dt;
            elapsed -= dt;
        }
    }

    private final StudioLight lighting = new StudioLight();
    private final OpeningFlight flight = new OpeningFlight();

    private void drawCloth(Canvas canvas) {
        if (cloth.isEmpty()) return;
        fillMesh();
        traceEdge();
        if(breeze<1 && (dipping || colored)) {
            vat.reflection(canvas, colored && dyed!=null ? dyed : naturalCloth,
                    vertices,MESH, (1-breeze)*(1-immersion));
        }
        for (int spread = 5; spread >= 1; spread--) {
            canvas.save();
            canvas.translate(spread * .70f, 2 + spread * .95f);
            paint.setColor((7 + (5 - spread) * 2) << 24 | 0x5a4733);
            canvas.drawPath(edge, paint);
            canvas.restore();
        }
        paint.setAlpha(255);
        boolean fullyOpen = colored && tied.isEmpty() && releasingKnot < 0 && dyed != null;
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
                if (breeze < 1 && !tied.isEmpty()) {
                    // Pinched cotton has alternating bright ridges and dark valleys.
                    for(int k=tied.nextSetBit(0); k>=0 && k<knots.size();k=tied.nextSetBit(k+1)) {
                        DyeCloth.Knot knot=visibleKnot(k);
                        float dx=(x-knot.x())/knot.radius(), dy=(y-knot.y())/knot.radius();
                        float d=dx*dx+dy*dy;
                        if(d>1.8f)continue;
                        double pleat=9*Math.atan2(dy,dx)+d*2.7+k*.83;
                        light-=(int)((1-d/1.8f)*(20+9*knot.tension())*(1+Math.sin(pleat)));
                    }
                    light=Math.max(90,light);
                }
                float fold = (float) Math.sin(x * 16f + y * 5f - atmosphere.time() * 3.2f);
                light -= (int) ((1 + fold) * (9 + 12 * drape) * (1 - (colored && tied.isEmpty() ? release : 0)));
                if (breeze > 0) {
                    float slope = hanging.dy(x+.035f,y) - hanging.dy(x-.035f,y);
                    light -= (int) (breeze * ((1 + fold) * (8 + 13*y) + Math.abs(slope)*430));
                    light = Math.max(55, light);
                }
                if (dipping && immersion>0 && point[1]>waterY) {
                    light -= (int)(65*smooth((point[1]-waterY)/(cloth.height()*.22f)));
                }
                light=Math.max(44,Math.min(255,light));
                int rgb = light << 16 | light << 8 | light;
                shading[vertex] = 0xff000000 | rgb;
                if (dipping || colored) {
                    float absorbed = exposure.penetration(x, y, deepest) * exposure.strength(y);
                    if (dipping && immersion>.015f) {
                        float ripple = (float)Math.sin(x*31+4*atmosphere.time())*.013f +
                                (float)Math.sin(67*x+1.7f*atmosphere.time())*.006f;
                        float above = (waterY-point[1])/cloth.height();
                        float rise = smooth((.078f+ripple-above)/.087f);
                        absorbed = Math.max(absorbed, rise*.86f);
                        // Thin wet glint just above the waterline.
                        if(above>0 && above<.072f) {
                            int glint = (int)(88*smooth(1-Math.abs(above-.03f-ripple)/.027f));
                            int lit = Math.min(255,light+glint);
                            rgb=lit<<16 | lit<<8 | lit;
                        }
                    }
                    wetColors[vertex] = Math.round(255f * absorbed) << 24 | rgb;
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
            float influence = 1f - distance / (knots.size()>8?.026f:.068f);
            if (influence <= 0f) continue;
            float tension = 1f - localRelease(i, distance);
            float squeeze = influence * influence * tension * (knot.wide() ? .49f : .36f) * (.86f+.14f*knot.tension());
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
        float lift = (1 - smooth(flatBlend)) * freeEdge * .028f * flutter;
        if (breeze > 0) {
            point[0] += breeze * cloth.width() * hanging.dx(x,y);
            // Match the sag of the line between the two pegs.
            float ropeY = -.055f + .29f*(.25f - .67f*fromCenter*fromCenter);
            lift += breeze * (ropeY * (1-y) + hanging.dy(x,y) - lift);
        }
        point[1] = cloth.top + (y + sag + dy + lift) * cloth.height();
        if (dipping && gathered > 0) {
            // A lagging hem trails the moving grip; underwater folds compress in perspective.
            point[0] -= gathered * y*y * .065f * driftSpeed * getWidth();
            point[1] += gathered * y * hemLag * cloth.height();
            if (immersion > 0 && point[1] > waterY) {
                float sub = (point[1] - waterY) / basin.height();
                float wet = smooth(immersion*8) * gathered;
                point[1] -= wet * basin.height() * sub * (1 - .54f/(1+sub));
                point[0] += wet * smooth(sub*18) * vat.refraction(point[0],point[1]);
            }
        }
    }

    private float knotTension(int index) {
        if (index < 0) return 0f;
        return tied.get(index) ? 1f : index == releasingKnot ? 1f - release : 0f;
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
            if (tied.get(i)) continue;
            DyeCloth.Knot knot = knots.get(i);
            float dx = x - knot.x();
            float dy = y - knot.y();
            float distance = dx * dx + dy * dy;
            opened = Math.max(opened, localRelease(i, distance) * (1f - smooth(distance / .075f)));
        }
        return opened;
    }

    private float revealAt(float x, float y) {
        float revealed = tied.isEmpty() ? release : 0f;
        if (revealed >= 1f) return 1f;
        for (int i = 0; i < knots.size(); i++) {
            if (tied.get(i)) continue;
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

    private final Path looseThread=new Path();
    private final Paint fibre=new Paint(Paint.ANTI_ALIAS_FLAG);
    private void pullThread(Canvas c,DyeCloth.Knot knot,float time){
        project(knot.x(),knot.y());
        float ax=point[0],ay=point[1],w=cloth.width();
        float bx=cloth.left+w*grabX,by=cloth.top+cloth.height()*grabY;
        float d=(float)Math.hypot(bx-ax,by-ay);
        float slack=w*.12f*Math.max(0,1-d/(w*.35f));
        float sway=(float)Math.sin(time*9)*slack*.27f;
        looseThread.rewind();
        looseThread.moveTo(ax,ay);
        looseThread.cubicTo(ax+sway,ay+slack,bx-sway,by+slack,bx,by);
        looseThread.rCubicTo(w*.06f,-w*.09f,-w*.12f,-w*.08f,0,0);
        fibre.setStyle(Paint.Style.STROKE);
        fibre.setStrokeCap(Paint.Cap.ROUND);
        fibre.setStrokeWidth(w*.010f);
        fibre.setColor(0x73070d1a);
        c.save();c.translate(w*.004f,w*.007f);c.drawPath(looseThread,fibre);c.restore();
        fibre.setStrokeWidth(w*.0065f);
        fibre.setColor(0xffc58343);c.drawPath(looseThread,fibre);
        fibre.setStrokeWidth(w*.003f);
        fibre.setColor(0xffffebbd);c.drawPath(looseThread,fibre);
    }

    private void drawCord(Canvas canvas, DyeCloth.Knot knot, float strength) {
        float size = cloth.width() * (knot.wide() ? .039f : .030f) * (1.1f-.1f*knot.tension());
        project(knot.x(), knot.y());
        canvas.save();
        canvas.clipPath(edge);
        canvas.translate(point[0], point[1]);
        canvas.scale(size, size);
        canvas.rotate((knot.x() - knot.y()) * 37f);
        int opacity = Math.round(255f * strength);
        paint.setAlpha(opacity);
        boolean wet = exposure.penetration(knot.x(), knot.y(), deepest) > .45f;
        canvas.drawBitmap(wet ? material.wetGather : material.dryGather, null, gatheredBounds, paint);
        int rope = opacity==255 ? canvas.save() : canvas.saveLayerAlpha(-2f,-2f,2f,2f,opacity);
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
    public boolean dispatchTouchEvent(MotionEvent event) {
        boolean consumed = super.dispatchTouchEvent(event);
        atmosphere.follow(this, event, consumed);
        return consumed;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (colored && tied.isEmpty() && release == 1f && dyed != null) {
            return handleHanging(event);
        }
        if(event.getActionMasked()!=MotionEvent.ACTION_MOVE)removeCallbacks(removeHeld);
        if (!editable || listener == null || cloth.isEmpty()) return false;
        if (dipping) return dipGesture(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                pressX=event.getX();pressY=event.getY();
                movedKnot=false;
                downKnot = hit(pressX,pressY);
                if(!colored && downKnot>=0)postDelayed(removeHeld,550);
                touching = colored ? downKnot >= 0 : cloth.contains(event.getX(), event.getY());
                if (!touching) return false;
                atmosphere.react(event.getX(), event.getY());
                grabX = (event.getX() - cloth.left) / cloth.width();
                grabY = (event.getY() - cloth.top) / cloth.height();
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                if (!touching) return true;
                if (!colored && downKnot >= 0 && !movedKnot && event.getEventTime()-event.getDownTime()>=550) {
                    removeHeld();
                    return true;
                }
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
                if(Math.hypot(event.getX()-pressX,event.getY()-pressY)>android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop()){
                    if(!movedKnot && colored && touching)CraftFeedback.playAt(this,CraftFeedback.KNOT,grabX,.65f);
                    movedKnot=true;
                    removeCallbacks(removeHeld);
                }
                if(colored && movedKnot && touching) invalidate();
                if (movedKnot && touching && downKnot >= 0 && !colored) {
                    float x = (event.getX() - cloth.left) / cloth.width();
                    float y = (event.getY() - cloth.top) / cloth.height();
                    movingKnot = new DyeCloth.Knot(
                            Math.max(DyeCloth.KNOT_MARGIN, Math.min(1f - DyeCloth.KNOT_MARGIN, x)),
                            Math.max(DyeCloth.KNOT_MARGIN, Math.min(1f - DyeCloth.KNOT_MARGIN, y)),
                            knots.get(downKnot).wide(),knots.get(downKnot).tension());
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

    private boolean handleHanging(MotionEvent event) {
        if (cloth.isEmpty()) return false;
        float x = event.getX(), y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                hangingTouch = true;
                hangingDrag = false;
                startX = x;
                startY = y;
                getParent().requestDisallowInterceptTouchEvent(true);
                if (!flat) hanging.grip((x-cloth.left)/cloth.width(), (y-cloth.top)/cloth.height());
            }
            case MotionEvent.ACTION_MOVE -> {
                if (!hangingTouch) return true;
                float dx = x-startX, dy = y-startY;
                if (Math.hypot(dx,dy) > android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop())
                    hangingDrag = true;
                if (hangingDrag && !flat) hanging.pull(dx/cloth.width(),dy/cloth.height());
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_UP -> {
                hanging.release();
                if (hangingTouch && !hangingDrag && event.getActionMasked() == MotionEvent.ACTION_UP) {
                    flat = !flat;
                    performClick();
                    CraftFeedback.play(this, CraftFeedback.CLOTH);
                }
                hangingTouch = false;
                getParent().requestDisallowInterceptTouchEvent(false);
            }
        }
        return true;
    }

    private boolean dipGesture(MotionEvent event) {
        if (dipListener == null) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            float x = event.getX(), y = event.getY();
            float slop = 12f * getResources().getDisplayMetrics().density;
            if (x < cloth.left - slop || x > cloth.right + slop ||
                    y < cloth.top - slop || y > cloth.bottom + cloth.height() * .1f) {
                if (!vat.inside(x,y)) return false;
                stirring = true;
                stirX = x;
                stirY = y;
                vat.touch(x,y,true);
                CraftFeedback.play(this,CraftFeedback.WATER);
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            pulling = true;
            startY = y;
            startX = x;
            dragDistance = Math.max(1f, Math.min(cloth.height()*1.05f, (getHeight()-startY)*.94f));
            dragOrigin = immersion;
            getParent().requestDisallowInterceptTouchEvent(true);
        } else if (stirring) {
            if (action == MotionEvent.ACTION_MOVE) {
                float x = event.getX(), y = event.getY();
                if (Math.hypot(x-stirX,y-stirY) > basin.width()*.012f) {
                    CraftFeedback.playAt(this,CraftFeedback.SWIRL,x/getWidth(),.8f);
                    vat.touch(x,y,false);
                    stirX=x;
                    stirY=y;
                }
            } else {
                stirring=false;
                if (action == MotionEvent.ACTION_UP) performClick();
            }
        } else if (pulling && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_MOVE)) {
            driftTarget = Math.max(-.21f,Math.min(.21f,(event.getX()-startX)/getWidth()));
            float depth = Math.max(0, Math.min(1, dragOrigin + (event.getY() - startY) / dragDistance));
            pulling = action == MotionEvent.ACTION_MOVE;
            if(depth>.17f && Math.abs(depth-immersion)>.012f)
                CraftFeedback.playAt(this,CraftFeedback.SWIRL,event.getX()/getWidth(),.64f);
            dipListener.change(depth, !pulling);
        } else if (pulling && (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN)) {
            pulling = false;
            dipListener.change(immersion, true);
        }
        return true;
    }

    private int hit(float x, float y) {
        int closest = -1;
        float touchRadius = Math.max(getResources().getDisplayMetrics().density * (colored ? 22f:15f), cloth.width() * (colored ? .09f : .082f));
        float smallest = touchRadius * touchRadius;
        for (int i = 0; i < knots.size(); i++) {
            if (!tied.get(i)) continue;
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
