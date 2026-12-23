package com.yingjian.feiyi.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.AppCompatImageView;
import androidx.core.content.res.ResourcesCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.data.Models.Heritage;
import com.yingjian.feiyi.ui.CatalogEdition.Frame;
import com.yingjian.feiyi.ui.CatalogEdition.Sheet;
import com.yingjian.feiyi.ui.CatalogEdition.Treatment;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** A recycled group of native, independently accessible cover links. */
final class GalleryAdapter extends RecyclerView.Adapter<GalleryAdapter.Holder> {
    private final CatalogCoverLoader loader;
    private final Consumer<Heritage> listener;
    private List<Sheet> sheets = Collections.emptyList();

    GalleryAdapter(CatalogCoverLoader loader, Consumer<Heritage> listener) {
        this.loader = loader;
        this.listener = listener;
        setHasStableIds(true);
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    void submit(List<Sheet> next) {
        if (sheets.equals(next)) return;
        var prior = sheets;
        var diff = androidx.recyclerview.widget.DiffUtil.calculateDiff(new androidx.recyclerview.widget.DiffUtil.Callback() {
            @Override public int getOldListSize() { return prior.size(); }
            @Override public int getNewListSize() { return next.size(); }
            @Override public boolean areItemsTheSame(int oldPos, int newPos) {
                return prior.get(oldPos).entries().get(0).id == next.get(newPos).entries().get(0).id;
            }
            @Override public boolean areContentsTheSame(int oldPos, int newPos) {
                return prior.get(oldPos).equals(next.get(newPos));
            }
        });
        sheets = next;
        diff.dispatchUpdatesTo(this);
    }

    @Override public long getItemId(int position) { return sheets.get(position).entries().get(0).id; }
    @Override public int getItemCount() { return sheets.size(); }
    @Override public int getItemViewType(int position) { return sheets.get(position).entries().size(); }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int count) {
        return new Holder(new Spread(parent.getContext(), count, listener));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.spread.bind(sheets.get(position), loader);
    }

    static CoverMotion.Shot photo(RecyclerView items, long id) {
        for (int row = 0; row < items.getChildCount(); row++) {
            if (!(items.getChildAt(row) instanceof Spread spread)) continue;
            for (int col = 0; col < spread.getChildCount(); col++) {
                Tile tile = (Tile) spread.getChildAt(col);
                if (tile.entry == null || tile.entry.id != id) continue;
                RectF art = new RectF();
                return tile.image.artwork(art) ? CoverMotion.read(tile.image, art, 10 * tile.u) : null;
            }
        }
        return null;
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final Spread spread;
        Holder(Spread spread) { super(spread); this.spread = spread; }
    }

    private static final class Spread extends ViewGroup {
        private final float density;
        private Sheet sheet;
        private float horizontal, vertical;

        Spread(Context context, int count, Consumer<Heritage> listener) {
            super(context);
            density = getResources().getDisplayMetrics().density;
            setLayoutParams(new RecyclerView.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            Typeface song = ResourcesCompat.getFont(context, R.font.ich_song);
            for (int i = 0; i < count; i++) addView(new Tile(context, listener, song));
        }

        void bind(Sheet value, CatalogCoverLoader loader) {
            sheet = value;
            for (int i = 0; i < getChildCount(); i++) {
                ((Tile) getChildAt(i)).bind(value.entries().get(i), value.frames()[i], loader);
            }
            requestLayout();
        }

        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            horizontal = width / 364f;
            int available = getParent() instanceof RecyclerView rv ? rv.getHeight() : 0;
            if (available == 0 && getParent() instanceof RecyclerView rv) available = rv.getMeasuredHeight();
            // Keep the footnotes on the first sheet above the tabs, including 320 x 640 phones.
            // In landscape or with the keyboard open, scroll rather than flatten the pictures.
            vertical = Math.max(horizontal * .79f, Math.min(available / 647f, horizontal * 1.06f));
            if (available == 0) vertical = horizontal;
            float textUnit = Math.min(density * 1.25f, Math.max(density * .86f, horizontal));
            for (int i = 0; i < getChildCount(); i++) {
                Frame f = sheet.frames()[i];
                Tile tile = (Tile) getChildAt(i);
                tile.units(textUnit, Math.round(f.height() * vertical));
                tile.measure(MeasureSpec.makeMeasureSpec(Math.round(f.width() * horizontal), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(Math.round((f.bottom() - f.y()) * vertical), MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(width, Math.round((sheet.height() + 21) * vertical));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            for (int i = 0; i < getChildCount(); i++) {
                Frame f = sheet.frames()[i];
                View link = getChildAt(i);
                int x = Math.round(f.x() * horizontal), y = Math.round(f.y() * vertical);
                link.layout(x, y, x + link.getMeasuredWidth(), y + link.getMeasuredHeight());
            }
        }
    }

    private static final class Tile extends ViewGroup {
        private final TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint place = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final FrameLayout photo;
        private final Cover image;
        private final ShadowArtView fallback;
        private final int ink, muted;
        private Heritage entry;
        private Frame frame;
        private String heading, region;
        private int photoHeight;
        private float u;
        private boolean cutout;
        private int washWidth;

        Tile(Context context, Consumer<Heritage> listener, Typeface song) {
            super(context);
            setFocusable(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setOnClickListener(view -> listener.accept(entry));
            setClipChildren(true);
            ink = context.getColor(R.color.edition_ink);
            muted = context.getColor(R.color.edition_origin);
            title.setTypeface(song);
            title.setLetterSpacing(.05f);
            place.setLetterSpacing(.025f);
            photo = new FrameLayout(context);
            photo.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            photo.setClipToOutline(true);
            photo.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline outline) {
                    outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), 10 * u);
                }
            });
            addView(photo);
            fallback = new ShadowArtView(context, null);
            image = new Cover(context);
            photo.addView(fallback);
            photo.addView(image);
        }

        void bind(Heritage next, Frame geometry, CatalogCoverLoader loader) {
            entry = next;
            frame = geometry;
            washWidth = -1;
            heading = CatalogEdition.title(next.title, frame.type() == Treatment.VERTICAL);
            region = CatalogEdition.location(next.region, frame.width() <= 175);
            setContentDescription(next.title + "，" + CatalogEdition.location(next.region, false) + "，" + next.category);
            boolean vase = "景德镇手工制瓷".equals(next.title);
            boolean puppet = "中国皮影戏".equals(next.title);
            cutout = (vase || puppet) && frame.type() == Treatment.VERTICAL;
            boolean banner = frame.type() == Treatment.THEATRE;
            photo.setBackgroundColor(vase ? 0xffd4ddd9 : puppet ? 0xffe7dac5
                    : banner ? Color.BLACK : getContext().getColor(R.color.edition_neutral));
            image.configure(vase, puppet, cutout, banner, next.id);
            if (vase || puppet) {
                image.setTag(null);
                image.setImageResource(vase ? R.drawable.explore_vase : R.drawable.explore_puppet);
                fallback.setVisibility(GONE);
                image.setVisibility(VISIBLE);
            } else {
                loader.bind(image, fallback, entry);
            }
            animate().cancel();
            setScaleX(1); setScaleY(1); setAlpha(1);
            requestLayout();
            invalidate();
        }

        void units(float unit, int height) {
            u = unit;
            photoHeight = height;
        }

        @Override protected void onMeasure(int w, int h) {
            photo.measure(w, MeasureSpec.makeMeasureSpec(photoHeight, MeasureSpec.EXACTLY));
            setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            photo.layout(0, 0, r - l, photoHeight);
            photo.invalidateOutline();
            heading = CatalogEdition.title(entry.title, frame.type() == Treatment.VERTICAL);
            region = CatalogEdition.location(entry.region, frame.width() <= 175);
            boolean banner = frame.type() == Treatment.THEATRE;
            boolean upright = frame.type() == Treatment.VERTICAL;
            if (washWidth != getWidth()) buildWash(upright, banner);
            float zoom = Math.min(getResources().getConfiguration().fontScale, 1.22f);
            title.setTextSize((upright ? 22 : banner ? 18 : 16) * u * zoom);
            place.setTextSize(11.5f * u * zoom);
            title.setColor(upright ? 0xff292b26 : banner ? 0xfffaf5ec : ink);
            place.setColor(upright ? 0xff5a5146 : banner ? 0xfff9f4eb : muted);
            if (upright) {
                region = region.replaceAll("[\\s　]+", "");
                title.setTextSize(Math.min(title.getTextSize(), (photoHeight - 30 * u) / (heading.length() * 1.15f)));
                place.setTextSize(Math.min(place.getTextSize(), (photoHeight - 28 * u) / (Math.max(1, region.length()) * 1.1f)));
            } else {
                float limit = getWidth() * (banner ? .35f : .82f);
                if (title.measureText(heading) > limit) title.setTextSize(Math.max(12 * u, title.getTextSize() * limit / title.measureText(heading)));
                if (!banner) {
                    float remaining = getWidth() - title.measureText(heading) - 6 * u;
                    if (place.measureText(region) > remaining) region = CatalogEdition.location(entry.region, true);
                    if (place.measureText(region) > remaining) region = "";
                }
                heading = TextUtils.ellipsize(heading, title, banner ? limit : getWidth(), TextUtils.TruncateAt.END).toString();
            }
        }

        private void buildWash(boolean upright, boolean banner) {
            washWidth = getWidth();
            if (!cutout && (upright || banner)) {
                int color = banner ? 0xff000000 : 0xffeee7dc;
                shade.setShader(new LinearGradient(0, 0, washWidth * (banner ? .46f : frame.width() > 240 ? .43f : .75f), 0,
                        new int[]{color, banner ? 0xff000000 : 0xcceee7dc, color & 0x00ffffff},
                        new float[]{0, banner ? .65f : .32f, 1}, Shader.TileMode.CLAMP));
            } else shade.setShader(null);
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            if (shade.getShader() != null) canvas.drawRoundRect(0, 0, getWidth(), photoHeight, 10 * u, 10 * u, shade);
            switch (frame.type()) {
                case VERTICAL -> {
                    column(canvas, heading, title, 41 * u, 1.18f);
                    column(canvas, region, place, 17 * u, 1.12f);
                }
                case THEATRE -> {
                    float x = 17 * u, y = photoHeight * .435f;
                    canvas.drawText(heading, x, y, title);
                    place.setStrokeWidth(u * .8f);
                    canvas.drawLine(x, y + 18 * u, x + 19 * u, y + 18 * u, place);
                    canvas.drawText(region, x + 28 * u, y + 23 * u, place);
                }
                case PHOTO -> {
                    float y = photoHeight + (getHeight() - photoHeight) * .62f
                            - (title.descent() + title.ascent()) * .5f;
                    canvas.drawText(heading, 0, y, title);
                    canvas.drawText(region, getWidth() - place.measureText(region), y, place);
                }
            }
        }

        private void column(Canvas canvas, String text, Paint paint, float center, float spacing) {
            float step = paint.getTextSize() * spacing;
            float y = 17 * u + (step - paint.descent() - paint.ascent()) * .5f;
            for (int i = 0; i < text.length(); i++) {
                canvas.drawText(text, i, i + 1, center - paint.measureText(text, i, i + 1) * .5f, y, paint);
                y += step;
            }
        }

        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            float factor = isPressed() ? .974f : 1f;
            animate().scaleX(factor).scaleY(factor).alpha(isPressed() ? .86f : 1f)
                    .setDuration(isPressed() ? 80 : 175).start();
        }

        @Override public CharSequence getAccessibilityClassName() { return "android.widget.Button"; }
    }

    private static final class Cover extends AppCompatImageView {
        private boolean vase, puppet, cutout, banner;
        private float focus, focusX;
        private boolean entireObject;
        private final Paint edges = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF frame = new RectF();

        Cover(Context context) { super(context); setScaleType(ImageView.ScaleType.CENTER_CROP); }

        void configure(boolean ceramic, boolean shadow, boolean isolated, boolean strip, long id) {
            vase = ceramic; puppet = shadow; cutout = isolated; banner = strip;
            focus = CatalogEdition.focus(id);
            focusX = id == 4 ? .78f : id == 37 ? .64f : .5f;
            // These particular studio photographs have plain edges. Keep the vase neck,
            // the outline of the New Year print and the instrument's headstock intact.
            entireObject = !strip && (id == 13 || id == 19 || id == 49);
            prepareEdges(getDrawable());
            invalidate();
        }

        @Override public void setImageDrawable(Drawable drawable) {
            super.setImageDrawable(drawable);
            if (entireObject) prepareEdges(drawable);
        }

        private void prepareEdges(Drawable drawable) {
            edges.setShader(entireObject && drawable instanceof android.graphics.drawable.BitmapDrawable image
                    ? new android.graphics.BitmapShader(image.getBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    : null);
        }

        boolean artwork(RectF area) {
            Drawable source = getDrawable();
            if (source == null || source.getIntrinsicWidth() < 1 || source.getIntrinsicHeight() < 1) return false;
            float iw = source.getIntrinsicWidth(), ih = source.getIntrinsicHeight();
            float w = getWidth(), h = getHeight();
            float scale, x, y;
            if (cutout && w < 1.3f * h) {
                scale = w * (vase ? 155f / 195 : 207f / 203) / iw;
                x = w * (vase ? 67f / 195 : 50f / 203);
                y = h * (vase ? 19f / 303 : 33f / 278);
            } else if (vase || puppet) {
                scale = Math.min(w * .9f / iw, h * 1.46f / ih);
                x = (w - iw * scale) * (cutout ? .77f : .54f);
                y = h * .055f;
            } else {
                float left = banner ? w * .30f : 0;
                scale = entireObject ? Math.min(w / iw, h / ih) : Math.max((w - left) / iw, h / ih);
                x = left + (w - left - iw * scale) * (entireObject && w > 1.6f * h ? .63f : focusX);
                y = (h - ih * scale) * focus;
            }
            area.set(x, y, x + iw * scale, y + ih * scale);
            return true;
        }

        @Override protected void onDraw(Canvas canvas) {
            if (!artwork(frame)) return;
            Drawable source = getDrawable();
            int state = canvas.save();
            canvas.translate(frame.left, frame.top);
            if (edges.getShader() != null && source instanceof android.graphics.drawable.BitmapDrawable image) {
                var bitmap = image.getBitmap();
                float zoom = frame.width() / bitmap.getWidth();
                canvas.scale(zoom, zoom);
                canvas.drawPaint(edges);
                canvas.restoreToCount(state);
                return;
            }
            float scale = frame.width() / source.getIntrinsicWidth();
            canvas.scale(scale, scale);
            source.draw(canvas);
            canvas.restoreToCount(state);
        }
    }
}
