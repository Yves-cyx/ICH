package com.yingjian.feiyi.ui.stage;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.yingjian.feiyi.R;

/** A backlit screen and a movable translucent puppet. The normalized pose survives any screen size. */
public final class TheatreView extends View {
    static final float HOME_X = .38f;
    static final float HOME_Y = .68f;
    private final Bitmap screen;
    private final Bitmap puppet;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF silk = new RectF();
    private final RectF figure = new RectF();
    private final float density;
    private final int touchSlop;
    private float x = HOME_X;
    private float y = HOME_Y;
    private boolean reversed;
    private boolean lit = true;
    private float brightness = 1f;
    private float bow;
    private ValueAnimator lighting;
    private ValueAnimator action;
    private int pointer = MotionEvent.INVALID_POINTER_ID;
    private float grabX, grabY, downX, downY;
    private boolean dragged;

    public TheatreView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        screen = ((BitmapDrawable) context.getDrawable(R.drawable.theatre_moon_screen)).getBitmap();
        puppet = ((BitmapDrawable) context.getDrawable(R.drawable.theatre_monkey)).getBitmap();
        shadow.setColorFilter(new PorterDuffColorFilter(0xff402019, PorterDuff.Mode.SRC_IN));
        shadow.setAlpha(58);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float width = Math.min(w, h * 2.65f);
        float height = Math.min(h, width * 1.15f);
        silk.set((w - width) / 2f, (h - height) / 2f, (w + width) / 2f, (h + height) / 2f);
        float inset = Math.min(7f * density, Math.min(width, height) * .035f);
        silk.inset(inset, inset);
        float aspect = puppet.getWidth() / (float) puppet.getHeight();
        float figureHeight = Math.min(silk.height() * .77f, silk.width() * .65f / aspect);
        figure.set(0, 0, figureHeight * aspect, figureHeight);
        placeFigure();
    }

    private void placeFigure() {
        figure.offsetTo(silk.left + x * (silk.width() - figure.width()),
                silk.top + y * (silk.height() - figure.height()));
    }

    void restore(float x, float y, boolean reversed, boolean lit) {
        this.x = clamp(x);
        this.y = clamp(y);
        this.reversed = reversed;
        this.lit = lit;
        brightness = lit ? 1f : 0f;
        placeFigure();
        invalidate();
    }

    float positionX() { return x; }
    float positionY() { return y; }
    boolean isReversed() { return reversed; }
    boolean isLit() { return lit; }

    void flip() { reversed = !reversed; invalidate(); }

    void resetPosition() {
        stopAction();
        x = HOME_X;
        y = HOME_Y;
        reversed = false;
        placeFigure();
        invalidate();
    }

    void performPose() {
        stopAction();
        action = ValueAnimator.ofFloat(0f, -.55f, 1f, .82f, 0f);
        action.setDuration(780);
        action.addUpdateListener(a -> {
            bow = (float) a.getAnimatedValue();
            invalidate();
        });
        action.start();
    }

    private void stopAction() {
        if (action != null) action.cancel();
        bow = 0f;
    }

    void toggleLight() {
        lit = !lit;
        if (lighting != null) lighting.cancel();
        lighting = ValueAnimator.ofFloat(brightness, lit ? 1f : 0f);
        lighting.setDuration(280);
        lighting.addUpdateListener(a -> {
            brightness = (float) a.getAnimatedValue();
            invalidate();
        });
        lighting.start();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (silk.isEmpty()) return;
        canvas.drawColor(0xff231b1a);
        paint.setColor(0xffa5774a);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density);
        float rim = density * 3f;
        canvas.drawRect(silk.left - rim, silk.top - rim, silk.right + rim, silk.bottom + rim, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xffffffff);
        canvas.save();
        canvas.clipRect(silk);
        canvas.drawBitmap(screen, null, silk, paint);
        canvas.save();
        canvas.translate(0, -Math.abs(bow) * figure.height() * .035f);
        canvas.rotate((reversed ? -1 : 1) * bow * 11f, figure.centerX(), figure.bottom);
        if (reversed) canvas.scale(-1, 1, figure.centerX(), figure.centerY());
        canvas.save();
        canvas.translate(figure.height() * .014f, figure.height() * .011f);
        canvas.drawBitmap(puppet, null, figure, shadow);
        canvas.restore();
        // Two slender manipulation rods stay behind the coloured hide.
        paint.setColor(0x80603a27);
        paint.setStrokeWidth(Math.max(1f, figure.width() * .008f));
        canvas.drawLine(figure.centerX(), figure.top + figure.height() * .43f,
                figure.centerX() - figure.width() * .18f, silk.bottom + silk.height(), paint);
        canvas.drawLine(figure.left + figure.width() * .64f, figure.centerY(),
                figure.right + figure.width() * .50f, silk.bottom + silk.height(), paint);
        paint.setColor(0xffffffff);
        canvas.drawBitmap(puppet, null, figure, paint);
        canvas.restore();
        paint.setColor(0xff21171e);
        paint.setAlpha(Math.round(195f * (1f - brightness)));
        canvas.drawRect(silk, paint);
        canvas.restore();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                if (!figure.contains(downX, downY)) return false;
                pointer = event.getPointerId(0);
                grabX = downX - figure.left;
                grabY = downY - figure.top;
                dragged = false;
                stopAction();
                invalidate();
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                int index = event.findPointerIndex(pointer);
                if (index >= 0) moveTo(event.getX(index), event.getY(index));
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(event.getActionIndex()) == pointer) {
                    int next = event.getActionIndex() == 0 ? 1 : 0;
                    pointer = event.getPointerId(next);
                    grabX = event.getX(next) - figure.left;
                    grabY = event.getY(next) - figure.top;
                    dragged = true;
                }
                return true;
            case MotionEvent.ACTION_UP:
                moveTo(event.getX(), event.getY());
                if (!dragged) performClick();
                releasePointer();
                return true;
            case MotionEvent.ACTION_CANCEL:
                releasePointer();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void moveTo(float touchX, float touchY) {
        if (!dragged && Math.hypot(touchX - downX, touchY - downY) <= touchSlop) return;
        dragged = true;
        x = clamp((touchX - grabX - silk.left) / Math.max(1f, silk.width() - figure.width()));
        y = clamp((touchY - grabY - silk.top) / Math.max(1f, silk.height() - figure.height()));
        placeFigure();
        invalidate();
    }

    private void releasePointer() {
        pointer = MotionEvent.INVALID_POINTER_ID;
        getParent().requestDisallowInterceptTouchEvent(false);
    }

    @Override public boolean performClick() {
        super.performClick();
        performPose();
        return true;
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT: x = clamp(x - .07f); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: x = clamp(x + .07f); break;
            case KeyEvent.KEYCODE_DPAD_UP: y = clamp(y - .10f); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: y = clamp(y + .10f); break;
            default: return super.onKeyDown(keyCode, event);
        }
        placeFigure();
        invalidate();
        return true;
    }

    private static float clamp(float value) { return Math.max(0f, Math.min(1f, value)); }

    @Override protected void onDetachedFromWindow() {
        if (lighting != null) lighting.cancel();
        brightness = lit ? 1f : 0f;
        stopAction();
        super.onDetachedFromWindow();
    }
}
