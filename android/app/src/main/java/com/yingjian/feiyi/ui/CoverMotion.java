package com.yingjian.feiyi.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;

import androidx.core.view.OneShotPreDrawListener;
import androidx.recyclerview.widget.RecyclerView;
import com.yingjian.feiyi.R;
import java.util.function.Supplier;

/** A temporary, non-interactive rendition of one cover in the content overlay. */
final class CoverMotion {
    record Shot(View page, View frame, Bitmap bitmap, RectF clip, RectF art, float radius, int background) {}

    private ValueAnimator active;

    void stop() {
        if (active != null) active.cancel();
    }

    // The two screens can crop the same source very differently, especially for the vase.
    static Shot read(ImageView image, RectF artwork, float radius) {
        if (!image.isShown() || !(image.getDrawable() instanceof BitmapDrawable drawable)) return null;
        Rect visible = new Rect();
        if (!image.getLocalVisibleRect(visible) || visible.height() < image.getHeight() * .7f) return null;
        RectF crop = new RectF(visible);
        int[] xy = new int[2];
        image.getLocationInWindow(xy);
        if (artwork == null) {
            artwork = new RectF(drawable.getBounds());
            image.getImageMatrix().mapRect(artwork);
        }
        if (artwork.isEmpty()) return null;
        crop.offset(xy[0], xy[1]);
        artwork.offset(xy[0], xy[1]);
        View frame = (View) image.getParent();
        int fill = image.getBackground() instanceof ColorDrawable layer ? layer.getColor() : 0;
        if (Color.alpha(fill) == 0 && frame.getBackground() instanceof ColorDrawable paper) fill = paper.getColor();
        View page = frame;
        while (page.getParent() instanceof View parent && parent.getId() != R.id.content) page = parent;
        return new Shot(page, frame, drawable.getBitmap(), crop, artwork, radius, fill);
    }

    void open(ViewGroup root, Shot from, ImageView cover) {
        schedule(root, from, () -> read(cover, null, 0), 295);
    }

    void close(ViewGroup root, Shot from, RecyclerView items, long id) {
        schedule(root, from, () -> GalleryAdapter.photo(items, id), 245);
    }

    private void schedule(ViewGroup root, Shot from, Supplier<Shot> destination, int millis) {
        if (from == null || (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled())) return;
        OneShotPreDrawListener.add(root, () -> {
            Shot to = destination.get();
            if (to == null || from.bitmap().isRecycled() || to.bitmap().isRecycled()) return;
            if (from.bitmap().getWidth() != to.bitmap().getWidth()
                    || from.bitmap().getHeight() != to.bitmap().getHeight()) return;
            stop();
            int[] where = new int[2];
            root.getLocationInWindow(where);
            FloatingCover overlay = new FloatingCover(root.getContext(), from, to, where);
            overlay.layout(0, 0, root.getWidth(), root.getHeight());
            View leaving = from.page(), entering = to.page();
            if (leaving.getParent() != null || entering.getParent() != root) return;
            // Reuse the outgoing views while the content crossfades. No screenshot or full-page bitmap.
            entering.animate().cancel();
            entering.setAlpha(0);
            leaving.animate().cancel();
            leaving.setAlpha(1);
            from.frame().setAlpha(0);
            root.getOverlay().add(leaving);
            root.getOverlay().add(overlay);
            to.frame().setAlpha(0);
            active = ValueAnimator.ofFloat(0, 1);
            active.setDuration(millis);
            active.setInterpolator(new PathInterpolator(.25f, .08f, .18f, 1f));
            active.addUpdateListener(a -> {
                float position = (float) a.getAnimatedValue();
                // Fade the two sets of text in sequence. Only the photograph spans the full move.
                leaving.setAlpha(Math.max(0, 1 - position / .40f));
                entering.setAlpha(Math.max(0, Math.min(1, (position - .38f) / .39f)));
                overlay.position(position);
            });
            active.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    root.getOverlay().remove(overlay);
                    root.getOverlay().remove(leaving);
                    entering.setAlpha(1);
                    leaving.setAlpha(1);
                    from.frame().setAlpha(1);
                    to.frame().setAlpha(1);
                    active = null;
                }
            });
            active.start();
        });
    }

    private static final class FloatingCover extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF clip = new RectF(), picture = new RectF();
        private final Path path = new Path();
        private final ArgbEvaluator colors = new ArgbEvaluator();
        private final Shot start, end;
        private final int[] offset;
        private float fraction;

        FloatingCover(Context context, Shot from, Shot to, int[] origin) {
            super(context);
            start = from;
            end = to;
            offset = origin;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void position(float progress) {
            fraction = progress;
            float reveal = Math.max(0, (fraction - .82f) / .18f);
            end.frame().setAlpha(reveal);
            setAlpha(1 - reveal);
            invalidate();
        }

        private float mix(float a, float b) { return a + (b - a) * fraction; }

        private void place(RectF dest, RectF a, RectF b) {
            dest.set(mix(a.left, b.left), mix(a.top, b.top), mix(a.right, b.right), mix(a.bottom, b.bottom));
            dest.offset(-offset[0], -offset[1]);
        }

        @Override protected void onDraw(Canvas canvas) {
            place(clip, start.clip(), end.clip());
            place(picture, start.art(), end.art());
            float radius = mix(start.radius(), end.radius());
            path.rewind();
            path.addRoundRect(clip, radius, radius, Path.Direction.CW);
            int save = canvas.save();
            canvas.clipPath(path);
            canvas.drawColor((int) colors.evaluate(fraction, start.background(), end.background()));
            canvas.drawBitmap(start.bitmap(), null, picture, paint);
            canvas.restoreToCount(save);
        }
    }
}
