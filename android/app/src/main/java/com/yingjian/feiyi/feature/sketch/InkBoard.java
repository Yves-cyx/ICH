package com.yingjian.feiyi.feature.sketch;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.yingjian.feiyi.feature.viewer.PuppetRenderer;
import java.util.Arrays;

/** A fixed 4:5 paper coordinate space. The guide is never part of the ink bitmap. */
public final class InkBoard extends View {
    private static final int PAPER = 0xfffffbef;
    private static final PorterDuffXfermode CLEAR = new PorterDuffXfermode(PorterDuff.Mode.CLEAR);
    private final Paint pen = brush();
    private final PuppetRenderer guide;
    private Bitmap paper, template;
    private String templateRole;
    private final Paint overlay = new Paint(Paint.FILTER_BITMAP_FLAG);
    private Canvas surface;
    private InkSheet sheet;
    private Runnable changed;
    private float[] points = new float[256];
    private int used, active = -1;
    private int color = 0xff252726;
    private boolean eraser;
    private float width = 8;
    private int currentColor;
    private float currentWidth;
    private boolean currentErase;

    public InkBoard(Context context, AttributeSet attributes) {
        super(context, attributes);
        guide = new PuppetRenderer(this);
        setClickable(true);
    }

    private static Paint brush() {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        return paint;
    }

    private static void prepare(Paint paint, Canvas c, int color, float width, boolean erase) {
        paint.setColor(color);
        paint.setStrokeWidth(Math.max(.5f, c.getWidth() * width / 1000f));
        paint.setXfermode(erase ? CLEAR : null);
    }

    private static void point(Canvas c, Paint paint, float[] coords, int i) {
        float x = coords[i] * c.getWidth();
        float y = coords[i+1] * c.getHeight();
        if (i == 0) c.drawPoint(x, y, paint);
        else c.drawLine(coords[i-2]*c.getWidth(), coords[i-1]*c.getHeight(), x, y, paint);
    }

    private static void paintSheet(InkSheet sheet, Canvas canvas, Paint pen) {
        for (InkSheet.Mark line : sheet.visible()) {
            prepare(pen, canvas, line.color(), line.width(), line.erase());
            for (int i = 0; i < line.points().length; i+=2) point(canvas, pen, line.points(), i);
        }
    }

    // Saving keeps only the drawing, with the same brush and eraser compositing as the screen.
    static Bitmap export(InkSheet sheet) {
        Bitmap print = Bitmap.createBitmap(1600, 2000, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(print);
        paintSheet(sheet, canvas, brush());
        canvas.drawColor(PAPER, PorterDuff.Mode.DST_OVER);
        return print;
    }

    void load(InkSheet drawing, Runnable onChanged) {
        sheet = drawing;
        changed = onChanged;
        rebuild();
    }

    void brush(int rgb, float size, boolean erase) {
        color = rgb;
        eraser = erase;
        width = size;
    }

    void rebuild() {
        active = -1;
        if (paper == null) return;
        paper.eraseColor(0);
        if (sheet != null) paintSheet(sheet, surface, pen);
        invalidate();
    }

    @Override protected void onMeasure(int width, int height) {
        int w = Math.min(MeasureSpec.getSize(width), MeasureSpec.getSize(height)*4/5);
        setMeasuredDimension(w, w*5/4);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (w == 0 || h == 0) return;
        saveCurrent();
        template = null;
        paper = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        surface = new Canvas(paper);
        rebuild();
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawColor(PAPER);
        if (sheet == null || paper == null) return;
        if (sheet.opacity > 0 && guide.ready()) {
            // The projection's colour matrix extracts leather from a photograph.
            // Composite opacity only afterwards, so 5% really means 5% for every ink.
            if (template == null || !sheet.role.equals(templateRole)) {
                if (template == null)
                    template = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
                else template.eraseColor(0);
                templateRole = sheet.role;
                guide.figure(new Canvas(template), sheet.role, "cinnabar",
                        getWidth()*.5f, getHeight()*.5f, getHeight()*.88f, false, 0, 0, false, 255);
            }
            overlay.setAlpha(sheet.opacity*255/100);
            canvas.drawBitmap(template, 0, 0, overlay);
        }
        canvas.drawBitmap(paper, 0, 0, null);
    }

    private void append(float x, float y) {
        float nx = Math.min(1, Math.max(0, x / getWidth()));
        float ny = Math.min(1, Math.max(0, y / getHeight()));
        if (used > 0 && Math.abs(nx-points[used-2]) + Math.abs(ny-points[used-1]) < .0006f) return;
        if (used == points.length) points = Arrays.copyOf(points, used*2);
        points[used++] = nx;
        points[used++] = ny;
        point(surface, pen, points, used-2);
    }

    void saveCurrent() {
        if (active < 0) return;
        active = -1;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
        if (used > 0) {
            sheet.add(currentColor, currentWidth, currentErase, Arrays.copyOf(points, used));
            used = 0;
            changed.run();
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled() || sheet == null || surface == null) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_CANCEL) {
            rebuild();
            return true;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            active = event.getPointerId(0);
            getParent().requestDisallowInterceptTouchEvent(true);
            used = 0;
            currentErase = eraser;
            currentColor = color;
            currentWidth = eraser ? Math.max(28f, width*2.5f) : width;
            prepare(pen, surface, currentColor, currentWidth, currentErase);
        }
        int index = event.findPointerIndex(active);
        if (index < 0) return true;
        for (int i = 0; i < event.getHistorySize(); i++)
            append(event.getHistoricalX(index,i), event.getHistoricalY(index,i));
        append(event.getX(index), event.getY(index));
        invalidate();
        if (action == MotionEvent.ACTION_UP || (action == MotionEvent.ACTION_POINTER_UP
                && index == event.getActionIndex())) {
            saveCurrent();
            performClick();
        }
        return true;
    }

    @Override public boolean performClick() { return super.performClick(); }
}
