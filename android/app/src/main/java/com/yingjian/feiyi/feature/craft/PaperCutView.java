package com.yingjian.feiyi.feature.craft;

import android.graphics.Bitmap;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.yingjian.feiyi.R;

import java.util.ArrayList;

public final class PaperCutView extends View {
    FreePaper free;
    void freeCut() { free=new FreePaper(this,atmosphere,renderer); }

    private final PaperCutDocument paper = new PaperCutDocument();
    private final PaperCutRenderer renderer = new PaperCutRenderer();
    private final WorkshopAtmosphere atmosphere;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path trace = new Path();
    private final Path scrap = new Path();
    private final RectF scrapBounds = new RectF();
    private final RectF board = new RectF();
    private static final int GRID = 28;
    private final float[] mesh = new float[(GRID+1)*(GRID+1)*2];
    private final int[] light = new int[mesh.length / 2];
    private Bitmap sheet;
    private float cachedPose = -1f;
    private int cachedCuts = -1;
    private boolean opening;
    private float grip;
    private float distance;
    private float angle;
    private final float[] stroke = new float[PaperCutDocument.MAX_COORDINATES - 16];
    private final DashPathEffect cutMarks = new DashPathEffect(new float[] { .020f, .018f }, 0f);
    private final DashPathEffect guideMarks = new DashPathEffect(new float[] { .026f, .017f }, 0f);
    private int size;
    private int pointer = -1;
    private float progress;
    private float scrapProgress = 1f;
    private boolean unfolded;
    private final StudioLight lighting = new StudioLight();
    private final OpeningFlight scraps = new OpeningFlight();
    private boolean sample;
    private boolean lesson;
    private int lessonFolds;
    private float foldOrigin;
    private CraftMotion animation;
    private CraftMotion dropAnimation;
    private Runnable onChanged = () -> {};
    private Runnable onInvalidCut = () -> {};

    public PaperCutView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        atmosphere = new WorkshopAtmosphere(context, R.drawable.craft_stage_paper, WorkshopAtmosphere.Scene.PAPER);
        renderer.objects = atmosphere.objects;
        setContentDescription(getContext().getText(R.string.paper_canvas_description));
    }

    void setListeners(Runnable changed, Runnable invalid) {
        onChanged = changed;
        onInvalidCut = invalid;
        if(free!=null){free.changed=changed;free.invalid=invalid;}
    }

    void showSample(PaperCutPattern pattern) {
        sample = true;
        pattern.cutSample(paper);
        progress = 1f;
        unfolded = true;
        invalidate();
    }

    void startLesson() {
        lesson = true;
        progress = 1f;
        invalidate();
    }

    boolean isLesson() {
        return lesson;
    }

    boolean isUnfolded() {
        return free==null ? unfolded : free.open;
    }

    int lessonFolds() {
        return lessonFolds;
    }

    boolean isLessonFolding() {
        return lesson && lessonFolds < 2;
    }

    boolean canUndo() {
        if(free!=null) return !free.busy() && !free.open && (hasCuts() || free.paper.count()>0);
        return paper.hasCuts() && !isAnimating();
    }

    boolean hasCuts() {
        return free==null ? paper.hasCuts() : !free.paper.cuts.isEmpty();
    }

    boolean canToggleFold() {
        if(free!=null) return hasCuts() && !free.busy();
        if (isAnimating()) return false;
        if (lesson) return isLessonFolding() || paper.cutCount() == PaperCutLesson.GUIDES.length;
        return unfolded || paper.hasCuts();
    }

    @StringRes int instruction() {
        if (isLessonFolding()) {
            return lessonFolds == 0 ? R.string.paper_lesson_fold_down : R.string.paper_lesson_fold_right;
        }
        if (lesson) {
            PaperCutLesson.Guide guide = currentGuide();
            return guide == null ? R.string.paper_lesson_reveal : guide.message;
        }
        return unfolded ? R.string.paper_open_hint : R.string.paper_folded_hint;
    }

    @StringRes int foldLabel() {
        if (isLessonFolding()) return lessonFolds == 0 ? R.string.paper_fold_down : R.string.paper_fold_right;
        if(free!=null && !free.open && free.paper.count()==0) return R.string.paper_display;
        return isUnfolded() ? R.string.paper_refold : R.string.paper_unfold;
    }

    boolean canSave() {
        if(free!=null)return free.open && !free.busy() && hasCuts();
        return unfolded && canUndo() && !paper.opened().isEmpty();
    }

    Path exportPath() {
        return new Path(free==null?paper.opened():free.paper.stages[0]);
    }

    ArrayList<float[]> snapshot() {
        return free==null ? paper.snapshot() : new ArrayList<>(free.paper.cuts);
    }

    void restore(ArrayList<float[]> saved, boolean open, boolean lessonActive, int folds) {
        paper.restore(saved);
        lesson = lessonActive;
        lessonFolds = folds;
        unfolded = open;
        progress = lesson ? foldedTarget() : open ? 1f : 0f;
        invalidate();
    }

    void undo() {
        if(free!=null){free.undo();return;}
        if (!canUndo()) return;
        clearScrap();
        paper.undo();
        cachedCuts = -1;
        invalidate();
        onChanged.run();
    }

    void toggleFold() {
        if(free!=null){free.toggle();return;}
        if (!canToggleFold()) return;
        if (isLessonFolding()) {
            advanceLessonFold();
            return;
        }
        cancelStroke();
        clearScrap();
        lesson = false;
        unfolded = !unfolded;
        animateTo(unfolded ? 1f : 0f, unfolded ? 1330 : 840);
    }

    private boolean isAnimating() {
        return animation != null || opening;
    }

    private float foldedTarget() {
        return 1f - .5f * lessonFolds;
    }

    private void advanceLessonFold() {
        pointer = -1;
        lessonFolds++;
        animateTo(foldedTarget(), 420);
    }

    private void animateTo(float target, int milliseconds) {
        boolean opening = target==1 && target>progress && paper.hasCuts();
        if (Math.abs(target-progress) > .06f) CraftFeedback.play(this, opening ? CraftFeedback.ROLL : CraftFeedback.PAPER);
        float from = progress;
        animation = new CraftMotion(this, milliseconds, t -> progress = from + (target - from) * t, () -> {
            animation = null;
            progress = target;
            if(opening) CraftFeedback.play(this,CraftFeedback.BLOOM);
            onChanged.run();
        });
        onChanged.run();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animation != null) animation.cancel();
        clearScrap();
        if(free!=null)free.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if(free!=null){ free.draw(canvas);return; }
        float padding = dp(sample ? 16 : 18);
        float outer = Math.max(0, Math.min(getWidth(), getHeight()) - 2 * padding);
        float cx = getWidth() * .5f;
        float cy = getHeight() * .5f;
        board.set(cx - outer * .5f, cy - outer * .5f, cx + outer * .5f, cy + outer * .5f);
        if (!sample) {
            atmosphere.draw(canvas, this, progress * .92f);
            if (paper.hasCuts()) atmosphere.outlook(canvas, getWidth(), getHeight(),
                    CraftMotion.ease((progress-.53f)/.47f));
            if (progress < 1 || !paper.hasCuts()) renderer.air(canvas, getWidth(), getHeight(), atmosphere.time());
        }
        float side = sheetSide(progress);
        if (side <= 0f) return;
        canvas.save();
        canvas.translate(hingeX(side, progress), hingeY(side, progress));
        canvas.scale(side, side);
        if (!sample && paper.hasCuts()) {
            float lift = CraftMotion.ease((progress-.70f)/.30f);
            float x = atmosphere.panX()*lift, y = atmosphere.panY()*lift;
            renderer.backlight(canvas, paper.opened(), progress, atmosphere.time(), x,y);
            canvas.translate(-.36f*x, -.32f*y);
            canvas.rotate(-16*x + lift*1.9f*(float)Math.sin(atmosphere.time()*1.6f));
            canvas.skew(.14f*x, -.12f*y);
            float zoom = 1 + .035f*(float)Math.sin(progress*Math.PI*2) - .089f*lift
                    + lift*atmosphere.focus()*.066f;
            canvas.scale(zoom,zoom);
        }
        if (!sample && pointer < 0 && !isAnimating()) wind(canvas, side);
        else drawSheet(canvas);
        if (scrapProgress < 1f) {
            renderer.scrap(canvas, scrap, scrapBounds.centerX(), scrapBounds.centerY(), scrapProgress);
        }
        if (progress == 0f) drawTrace(canvas);
        canvas.restore();
        if (!sample) {
            float open = paper.hasCuts() ? progress : 0;
            lighting.reveal(canvas,this,open,atmosphere.time());
            scraps.offcuts(canvas,getWidth(),getHeight(),outer,open,atmosphere.time());
        }
        if (!sample && paper.hasCuts() && progress > .6f)
            atmosphere.foreground(canvas,getWidth(),getHeight(),CraftMotion.ease((progress-.6f)/.4f));
        if (!sample) atmosphere.drawReaction(canvas, getWidth());
        if (!unfolded && progress == 0f && canToggleFold() && pointer < 0) {
            float y = board.centerY() + board.width() * .46f;
            float rise = dp(4) * (float) Math.sin(atmosphere.time()*5);
            paint.setColor(0x991c0e06);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(cx-dp(47), y-dp(16), cx+dp(47), y+dp(16), dp(16), dp(16), paint);
            paint.setColor(0xffffe2ac);
            paint.setTextSize(dp(13));
            canvas.drawText(getResources().getString(R.string.paper_pull), cx-dp(19), y+dp(5), paint);
            paint.setStrokeWidth(dp(1.7f));
            canvas.drawLine(cx-dp(34), y+rise+dp(2), cx-dp(29), y+rise-dp(3), paint);
            canvas.drawLine(cx-dp(29), y+rise-dp(3), cx-dp(24), y+rise+dp(2), paint);
        }
    }

    private void drawSheet(Canvas canvas) {
        renderer.liftLight=sample?0:atmosphere.focus()*.7f;
        renderer.sheet(canvas, paper.folded(), paper.opened(), progress, !sample, lesson && lessonFolds == 0);
        if (isLessonFolding() && !isAnimating() && pointer < 0) drawFoldGuide(canvas);
        if (progress == 0f) drawCutGuide(canvas);
    }

    // Cache the cut geometry, then bend its surface and light each vertex in the same gust.
    private void wind(Canvas canvas, float side) {
        float left = progress >= .5f ? -1f : 0f;
        float top = progress == 1f ? -1f : 0f;
        float w = 1.08f - left, h = 1.08f - top;
        if (cachedPose != progress || cachedCuts != paper.cutCount() || sheet == null) {
            int width = Math.min(1240, Math.max(2, Math.round(side * w)));
            int height = Math.max(2, Math.round(width * h / w));
            if (sheet == null || sheet.getWidth() != width || sheet.getHeight() != height)
                sheet = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            sheet.eraseColor(0);
            Canvas flat = new Canvas(sheet);
            flat.scale(width/w, height/h);
            flat.translate(.04f-left, .04f-top);
            drawSheet(flat);
            cachedPose = progress;
            cachedCuts = paper.cutCount();
        }
        float t = atmosphere.time();
        float gust = .55f + .45f * (float) Math.sin(t * 2.6);
        for (int i = 0; i < light.length; i++) {
            float u = (i % (GRID+1)) / (float) GRID, v = (i / (GRID+1)) / (float) GRID;
            float edge = (u-.5f)*(u-.5f) + (v-.5f)*(v-.5f);
            float phase = u * 7.1f - t * 4.3f + v * 2f;
            float wave = (float) Math.sin(phase);
            float curl = edge * gust * (.56f + .44f * wave);
            mesh[2*i] = left - .04f + w * (u + .15f * curl * (1-2*u) + .017f * wave * v);
            mesh[2*i+1] = top - .04f + h * (v - .24f * curl + .022f * wave * (v+.2f));
            int shade = Math.round(252 - (1 + (float) Math.cos(phase)) * (10 + 24 * gust) * (.4f + edge));
            float ray = u + .47f*v - .65f - .34f*(float)Math.sin(t*1.81f) + atmosphere.panX();
            float luster = Math.max(0, 1-3.6f*Math.abs(ray));
            int glow = (int)(luster*luster*31);
            light[i] = 0xff000000 | Math.min(255,shade+glow) << 16
                    | Math.min(255,shade+glow/2) << 8 | shade;
        }
        paint.setFilterBitmap(true);
        paint.setAlpha(255);
        canvas.drawBitmapMesh(sheet, GRID, GRID, mesh, 0, light, 0, paint);
    }

    private void clearScrap() {
        if (dropAnimation != null) dropAnimation.cancel();
        scrapProgress = 1f;
    }

    private void dropScrap() {
        clearScrap();
        scrap.computeBounds(scrapBounds, true);
        scrapProgress = 0f;
        dropAnimation = new CraftMotion(this, 1000, t -> scrapProgress = t, () -> dropAnimation = null);
    }

    private void drawTrace(Canvas canvas) {
        if (size < 4) return;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(.044f);
        paint.setColor(0x6e450e04);
        canvas.drawPath(trace, paint);
        paint.setStrokeWidth(.010f);
        paint.setColor(0xfff4d6a5);
        paint.setPathEffect(cutMarks);
        canvas.drawPath(trace, paint);
        paint.setPathEffect(null);
        renderer.scissors(canvas, stroke[size-2], stroke[size-1], angle, distance, atmosphere.time());
    }

    @Nullable private PaperCutLesson.Guide currentGuide() {
        int index = paper.cutCount();
        return lesson && !isLessonFolding() && index < PaperCutLesson.GUIDES.length
                ? PaperCutLesson.GUIDES[index] : null;
    }

    private void drawCutGuide(Canvas canvas) {
        PaperCutLesson.Guide guide = currentGuide();
        if (guide == null || isAnimating()) return;
        paint.setColor(0xffffd19a);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.008f);
        paint.setPathEffect(guideMarks);
        canvas.drawPath(guide.path, paint);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(guide.startX(), guide.startY(), .021f, paint);
    }

    private void drawFoldGuide(Canvas canvas) {
        boolean down = lessonFolds == 0;
        canvas.save();
        if (!down) {
            canvas.translate(0f, .5f);
            canvas.rotate(-90f);
        }
        paint.setColor(0xcaffdbaa);
        paint.setStrokeWidth(.012f);
        paint.setPathEffect(guideMarks);
        float half = down ? .95f : .46f;
        canvas.drawLine(-half, 0f, half, 0f, paint);
        paint.setPathEffect(null);
        canvas.drawLine(0f, -.56f, 0f, .34f, paint);
        canvas.drawLine(0f, .34f, -.16f, .13f, paint);
        canvas.drawLine(0f, .34f, .16f, .13f, paint);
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
        if(free!=null)return free.touch(event);
        if (opening) {
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                progress = Math.max(0f, Math.min(.99f, (grip - event.getY()) / (board.width() * .75f)));
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL
                    || event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) {
                opening = false;
                unfolded = progress > .24f && event.getActionMasked() == MotionEvent.ACTION_UP;
                if (unfolded) lesson = false;
                animateTo(unfolded ? 1f : 0f, (int) (240 + 740 * (unfolded ? 1-progress : progress)));
            }
            return true;
        }
        if (sample || isAnimating() || board.isEmpty()) return false;
        if (isLessonFolding()) return handleFoldGesture(event);
        if (unfolded && paper.hasCuts()) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                atmosphere.react(event.getX(),event.getY());
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP) performClick();
            return true;
        }
        if (!unfolded && canToggleFold() && event.getActionMasked() == MotionEvent.ACTION_DOWN
                && event.getY() >= board.centerY() + board.width() * .397f) {
            opening = true;
            grip = event.getY();
            clearScrap();
            getParent().requestDisallowInterceptTouchEvent(true);
            onChanged.run();
            return true;
        }
        if (unfolded || progress != 0f || (lesson && currentGuide() == null)) return false;
        float side = board.width() * .76f;
        float left = board.centerX() - side * .5f;
        float top = board.centerY() - side * .5f;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                float x = (event.getX() - left) / side;
                float y = (event.getY() - top) / side;
                float tolerance = dp(18) / side;
                if (x < -tolerance || y < -tolerance || x > 1f + tolerance || y > 1f + tolerance) return false;
                getParent().requestDisallowInterceptTouchEvent(true);
                pointer = event.getPointerId(0);
                atmosphere.react(event.getX(), event.getY());
                distance = 0;
                size = 0;
                trace.reset();
                append(x, y, 0f);
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                int index = event.findPointerIndex(pointer);
                if (index < 0) return true;
                int oldSize=size;
                float step = dp(2) / side;
                for (int i = 0; i < event.getHistorySize(); i++) {
                    append((event.getHistoricalX(index, i) - left) / side,
                            (event.getHistoricalY(index, i) - top) / side, step);
                }
                append((event.getX(index) - left) / side, (event.getY(index) - top) / side, step);
                if(size>oldSize && size>=6) CraftFeedback.playAt(this,CraftFeedback.SNIP,event.getX(index)/getWidth(),.73f);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                if (pointer < 0) return true;
                append((event.getX() - left) / side, (event.getY() - top) / side, 0f);
                if (size >= 6) {
                    PaperCutLesson.Guide guide = currentGuide();
                    float[] cut = closedCut(dp(14) / side, dp(24) / side);
                    if (cut != null && (guide == null || guide.follows(stroke, size)) && paper.cut(cut, scrap)) {
                        atmosphere.react(event.getX(), event.getY());
                        cachedCuts = -1;
                        CraftFeedback.play(this, CraftFeedback.SNIP);
                        dropScrap();
                        onChanged.run();
                    } else onInvalidCut.run();
                }
                cancelStroke();
                return true;
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                cancelStroke();
                return true;
            }
            default -> { return true; }
        }
    }

    private boolean handleFoldGesture(MotionEvent event) {
        boolean vertical = lessonFolds == 0;
        float target = foldedTarget();
        float side = sheetSide(target);
        float x = (event.getX() - hingeX(side, target)) / side;
        float y = (event.getY() - hingeY(side, target)) / side;
        float along = vertical ? y : x;
        float across = vertical ? x : y;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                if (along < -1.08f || along > .08f
                        || across < (vertical ? -1.08f : -.08f) || across > 1.08f) return false;
                getParent().requestDisallowInterceptTouchEvent(true);
                pointer = event.getPointerId(0);
                foldOrigin = along;
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                if (pointer < 0) return true;
                float travel = Math.min(.42f, Math.max(0f, (along - foldOrigin) * .6f));
                progress = target - travel;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                if (pointer < 0) return true;
                pointer = -1;
                if (along >= -.04f && along - foldOrigin >= .30f) advanceLessonFold();
                else animateTo(target, 200);
                return true;
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                if (pointer >= 0) {
                    pointer = -1;
                    animateTo(target, 200);
                }
                return true;
            }
            default -> { return true; }
        }
    }

    private void cancelStroke() {
        pointer = -1;
        size = 0;
        trace.reset();
        invalidate();
    }

    private void append(float x, float y, float step) {
        x = Math.max(0f, Math.min(1f, x));
        y = Math.max(0f, Math.min(1f, y));
        if (size > 0 && Math.hypot(x - stroke[size - 2], y - stroke[size - 1]) <= step) return;
        if (size >= stroke.length) {
            // Preserve the newest endpoint if a very long gesture fills the buffer.
            size -= 2;
        }
        if (size >= 2) {
            float dx = x - stroke[size-2], dy = y - stroke[size-1];
            distance += (float) Math.hypot(dx, dy);
            if (dx != 0 || dy != 0) {
                float target = (float) Math.toDegrees(Math.atan2(dy, dx));
                angle = size == 2 ? target : angle + .45f * (((target-angle)%360f+540f)%360f-180f);
            }
        }
        stroke[size++] = x;
        stroke[size++] = y;
        if (size == 2) trace.moveTo(x, y);
        else trace.lineTo(x, y);
    }

    @Nullable
    private float[] closedCut(float edgeTolerance, float loopTolerance) {
        float firstX = stroke[0];
        float firstY = stroke[1];
        float lastX = stroke[size - 2];
        float lastY = stroke[size - 1];
        float first = edge(firstX, firstY, edgeTolerance);
        float last = edge(lastX, lastY, edgeTolerance);
        if (first < 0f || last < 0f) {
            if (Math.hypot(firstX - lastX, firstY - lastY) > loopTolerance) return null;
            return java.util.Arrays.copyOf(stroke, size);
        }

        // Travel around the shorter perimeter arc so a corner cut drops the smaller piece.
        float[] polygon = java.util.Arrays.copyOf(stroke, size + 12);
        placeOnEdge(polygon, 0, first);
        placeOnEdge(polygon, size - 2, last);
        float clockwise = (first - last + 4f) % 4f;
        int end = size;
        if (clockwise <= 2f) {
            for (int corner = (int) Math.floor(last) + 1; corner < last + clockwise; corner++) {
                placeOnEdge(polygon, end, corner % 4);
                end += 2;
            }
        } else {
            for (int corner = (int) Math.ceil(last) - 1; corner > last - (4f - clockwise); corner--) {
                placeOnEdge(polygon, end, Math.floorMod(corner, 4));
                end += 2;
            }
        }
        return java.util.Arrays.copyOf(polygon, end);
    }

    private static float edge(float x, float y, float tolerance) {
        float distance = Math.min(Math.min(x, y), Math.min(1f - x, 1f - y));
        if (distance > tolerance) return -1f;
        if (distance == y) return x;
        if (distance == 1f - x) return 1f + y;
        if (distance == 1f - y) return 3f - x;
        return 4f - y;
    }

    private static void placeOnEdge(float[] points, int at, float perimeter) {
        float t = perimeter % 4f;
        points[at] = t < 1f ? t : t < 2f ? 1f : t < 3f ? 3f - t : 0f;
        points[at + 1] = t < 1f ? 0f : t < 2f ? t - 1f : t < 3f ? 1f : 4f - t;
    }

    private float dp(float amount) {
        return amount * getResources().getDisplayMetrics().density;
    }

    private float sheetSide(float pose) {
        return board.width() * (.76f - .52f * Math.min(pose, .5f));
    }

    private float hingeX(float side, float pose) {
        return board.centerX() - side * .5f * Math.max(0f, 1f - 2f * pose);
    }

    private float hingeY(float side, float pose) {
        return board.centerY() - side * .5f * Math.min(1f, 2f * (1f - pose));
    }

}
