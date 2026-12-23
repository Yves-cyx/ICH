package com.yingjian.feiyi.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.res.ResourcesCompat;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.data.Models.CraftWork;
import com.yingjian.feiyi.data.Models.Work;
import com.yingjian.feiyi.databinding.PageProfileBinding;
import com.yingjian.feiyi.feature.craft.CraftWorks;
import com.yingjian.feiyi.feature.craft.CraftWorks.SavedWork;
import com.yingjian.feiyi.navigation.ExperienceLinks.Target;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Counts unique pieces, keeping a local print and its uploaded copy together. */
final class ProfileShelf {
    private static final ExecutorService PHOTOS = Executors.newFixedThreadPool(2);
    private final PageProfileBinding ui;
    private final FeiyiViewModel model;
    private final Context context;
    private final Consumer<SavedWork> preview;
    private final Consumer<CraftWork> cloud;
    private final Consumer<Work> puppet;
    private final Consumer<Target> start;
    private List<SavedWork> local = new ArrayList<>();
    private List<Object> displayed;
    private int lastStampCount = -1;

    ProfileShelf(PageProfileBinding page, FeiyiViewModel model, Consumer<SavedWork> preview,
                 Consumer<CraftWork> cloud, Consumer<Work> puppet, Consumer<Target> start) {
        this.ui = page;
        this.model = model;
        this.preview = preview;
        this.cloud = cloud;
        this.puppet = puppet;
        this.start = start;
        context = ui.getRoot().getContext();
        ui.getRoot().addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) ->
                ui.portfolio.setHeight(b - t));
        ui.getRoot().setOnScrollChangeListener((View v, int x, int y, int oldX, int oldY) ->
                ui.portfolio.shadeStatusBar(y));
    }

    void reload() {
        WeakReference<ProfileShelf> weak = new WeakReference<>(this);
        Context app = context.getApplicationContext();
        PHOTOS.execute(() -> {
            var entries = Arrays.asList(CraftWorks.listSaved(app));
            ProfileShelf owner = weak.get();
            if (owner != null) owner.ui.getRoot().post(() -> {
                if (!owner.ui.getRoot().isAttachedToWindow()) return;
                owner.local = entries;
                owner.refresh();
            });
        });
    }

    void refresh() {
        SharedPreferences prefs = Passport.book(context, model.profileScope());
        stamps(prefs);
        ui.visitedCount.setText(counter(Passport.readEntries(prefs).size()));
        HashSet<Long> ids = new HashSet<>(model.favoriteIds.getValue());
        for (var entry : model.localFavorites()) ids.add(entry.id);
        boolean member = Boolean.TRUE.equals(model.signedIn.getValue());
        boolean unavailable = member && (model.favoritesNote.getValue() != null
                || Boolean.TRUE.equals(model.favoritesLoading.getValue()));
        ui.favoriteCount.setText(collectionCounter(ids.size(), unavailable));
        var pieces = uniquePieces(local, model.craftWorks.getValue(), model.works.getValue());
        boolean syncPending = member && (model.worksNote.getValue() != null
                || Boolean.TRUE.equals(model.worksLoading.getValue()));
        ui.workCount.setText(collectionCounter(pieces.size(), syncPending));
        List<Object> first = pieces.subList(0, Math.min(3, pieces.size()));
        if (first.equals(displayed)) return;
        displayed = new ArrayList<>(first);
        ui.workStrip.removeAllViews();
        for (int i = 0; i < 3; i++) {
            Object entry = i < first.size() ? first.get(i) : null;
            FrameLayout tile = frame(i);
            if (entry instanceof SavedWork saved) {
                ImageView view = image(tile);
                bindLocal(view, saved);
                link(tile, saved.title(), () -> preview.accept(saved));
            } else if (entry instanceof CraftWork remote) {
                ImageView view = image(tile);
                model.loadCraftWorkImage(remote.id, bytes -> bindRemote(view, bytes), ignored -> {});
                link(tile, remote.title, () -> cloud.accept(remote));
            } else if (entry instanceof Work work) {
                ShadowArtView art = new ShadowArtView(context, null);
                art.showWork(work, true, false);
                tile.addView(art);
                link(tile, work.name, () -> puppet.accept(work));
            } else invitation(tile, i);
        }
    }

    static List<Object> uniquePieces(List<SavedWork> local, List<CraftWork> cloud, List<Work> puppets) {
        List<Object> items = new ArrayList<>(local);
        HashSet<String> seen = new HashSet<>();
        for (SavedWork entry : local) {
            CraftWorks.UploadMetadata key = CraftWorks.parseMetadata(entry.file());
            if (key != null) seen.add(key.clientId());
        }
        for (CraftWork work : cloud) if (work.clientId == null || seen.add(work.clientId)) items.add(work);
        items.addAll(puppets);
        return items;
    }

    private void stamps(SharedPreferences prefs) {
        int earned = Passport.count(prefs);
        if (lastStampCount == earned) return;
        lastStampCount = earned;
        ui.stampStrip.setContentDescription(context.getString(R.string.folio_stamps_count, earned));
        ui.stampStrip.removeAllViews();
        Passport.Stamp[] order = {Passport.Stamp.READ, Passport.Stamp.PAPER,
                Passport.Stamp.GALLERY, Passport.Stamp.DYE, Passport.Stamp.TYPE,
                Passport.Stamp.QUIZ, Passport.Stamp.STAGE};
        Arrays.sort(order, (a, b) -> Long.compare(prefs.getLong(b.name(), 0), prefs.getLong(a.name(), 0)));
        for (int i = 0; i < 4; i++) {
            Passport.Stamp kind = order[i];
            ImageView seal = new ImageView(context);
            seal.setImageDrawable(StampSheet.seal(context, kind));
            seal.setScaleType(ImageView.ScaleType.FIT_CENTER);
            seal.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (!prefs.contains(kind.name())) {
                seal.setColorFilter(context.getColor(R.color.ich_ochre));
                seal.setAlpha(.21f);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            if (i > 0) lp.setMarginStart(dp(10));
            ui.stampStrip.addView(seal, lp);
        }
    }

    static String collectionCounter(int n, boolean incomplete) {
        return incomplete && n == 0 ? "—" : counter(n);
    }

    private static String counter(int n) { return String.format(Locale.ROOT, "%02d", n); }
    private int dp(int size) { return Math.round(size * context.getResources().getDisplayMetrics().density); }

    private FrameLayout frame(int index) {
        FrameLayout tile = new FrameLayout(context);
        GradientDrawable paper = new GradientDrawable();
        paper.setColor(context.getColor(R.color.edition_neutral));
        paper.setCornerRadius(dp(11));
        tile.setBackground(paper);
        tile.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        if (index != 0) lp.setMarginStart(dp(7));
        ui.workStrip.addView(tile, lp);
        return tile;
    }

    private void link(View tile, String description, Runnable action) {
        tile.setContentDescription(description);
        tile.setFocusable(true);
        tile.setOnClickListener(v -> action.run());
    }

    private ImageView image(ViewGroup tile) {
        ImageView art = new ImageView(context);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setImageResource(R.drawable.ic_my_works);
        art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(art);
        return art;
    }

    private void invitation(FrameLayout tile, int index) {
        Target where = new Target[]{Target.PAPER, Target.DYE, Target.WATERFALL}[index];
        int art = new int[]{R.drawable.craft_paper_photo, R.drawable.craft_dye_photo, R.drawable.explore_waterfall}[index];
        String action = new String[]{"去剪纸", "去扎染", "去演戏"}[index];
        image(tile).setImageResource(art);
        TextView title = new TextView(context);
        title.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        title.setTypeface(ResourcesCompat.getFont(context, R.font.ich_song));
        title.setTextColor(Color.WHITE);
        title.setTextSize(13);
        title.setText(action);
        title.setPadding(0, 0, 0, dp(8));
        title.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0, 0x08000000, 0xb6180c03}));
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(title);
        link(tile, action, () -> start.accept(where));
    }

    private static void bindLocal(ImageView view, SavedWork entry) {
        WeakReference<ImageView> target = new WeakReference<>(view);
        PHOTOS.execute(() -> deliver(target, CraftWorks.decodeImage(entry.file(), 420)));
    }

    private static void bindRemote(ImageView view, byte[] bytes) {
        WeakReference<ImageView> target = new WeakReference<>(view);
        PHOTOS.execute(() -> {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = 1;
            while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 840) opts.inSampleSize *= 2;
            deliver(target, BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts));
        });
    }

    private static void deliver(WeakReference<ImageView> target, Bitmap bitmap) {
        ImageView view = target.get();
        if (view == null || bitmap == null) return;
        view.post(() -> {
            // A vertical woodblock print has a signature near the foot of the sheet.
            // Extend its paper tone through the square frame and keep the entire print.
            if (bitmap.getHeight() > bitmap.getWidth()) {
                view.setScaleType(ImageView.ScaleType.FIT_CENTER);
                view.setBackgroundColor(bitmap.getPixel(0, 0));
            }
            view.setImageBitmap(bitmap);
        });
    }
}
