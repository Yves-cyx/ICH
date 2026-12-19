package com.yingjian.feiyi.feature.craft;

import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import com.yingjian.feiyi.ui.Passport;
import android.text.method.LinkMovementMethod;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.text.HtmlCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.databinding.ActivityTieDyeBinding;
import com.yingjian.feiyi.databinding.DialogCraftPhotoBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class TieDyeActivity extends AppCompatActivity {
    private static final int MAX_KNOTS = 5;
    private static final float MIN_SPACING = .125f;

    private enum Stage { BIND, DIP, UNTIE, OPEN }

    private final ArrayList<DyeCloth.Knot> knots = new ArrayList<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<String> saveDocument = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("image/png"), uri -> {
                if (uri != null) save(uri);
            });

    private ActivityTieDyeBinding binding;
    private Stage stage = Stage.BIND;
    private Bitmap dyed;
    private int tied;
    private float immersion;
    private int releasingKnot = -1;
    private float release = 1f;
    private boolean busy;
    private boolean wide;
    private boolean alive = true;
    private CraftMotion animation;
    private float deepest;
    private float gathered;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityTieDyeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.yingjian.feiyi.ui.Guide.attach(this, binding.toolbar, "扎染");
        CraftFeedback.bind(this, binding.toolbar, binding.fabric);
        if (state != null) restore(state);
        binding.toolbar.setNavigationOnClickListener(view -> finish());
        binding.toolbar.getMenu().add(R.string.dye_process_title)
                .setOnMenuItemClickListener(item -> {
                    showProcessPhoto();
                    return true;
                })
                .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_IF_ROOM);
        binding.ties.check(wide ? R.id.dye_tie_wide : R.id.dye_tie_small);
        binding.ties.setOnCheckedChangeListener((group, checkedId) -> wide = checkedId == R.id.dye_tie_wide);
        binding.fabric.setListener(this::touchCloth);
        binding.fabric.setDipListener((depth, finished) -> {
            if (stage != Stage.DIP || busy) return;
            if (deepest < .12f && depth >= .12f) CraftFeedback.play(binding.fabric, CraftFeedback.WATER);
            immersion = depth;
            deepest = Math.max(deepest, depth);
            redraw();
            if (finished && deepest >= .22f) liftCloth();
            else if (finished) {
                busy = true;
                animate(300, t -> immersion = depth * (1f - t), () -> {
                    deepest = 0;
                    binding.fabric.exposure.restore(null);
                    busy = false;
                });
            }
        });
        binding.secondary.setOnClickListener(view -> {
            if (stage == Stage.OPEN) {
                knots.clear();
                dyed = null;
                tied = 0;
                immersion = gathered = deepest = 0f;
                stage = Stage.BIND;
            } else if (stage == Stage.BIND && !knots.isEmpty()) {
                knots.remove(knots.size() - 1);
                tied = (1 << knots.size()) - 1;
            }
            refresh();
        });
        binding.advance.setOnClickListener(view -> {
            if (busy) return;
            switch (stage) {
                case BIND -> startDye();
                case DIP -> {
                    busy = true;
                    refresh();
                    CraftFeedback.play(binding.fabric, CraftFeedback.WATER);
                    animate(2500, t -> deepest = immersion = Math.min(1, t * 2f), this::liftCloth);
                }
                case UNTIE -> untie(Integer.numberOfTrailingZeros(tied));
                case OPEN -> CraftWorks.chooseDestination(this, () -> save(null),
                        () -> saveDocument.launch("遗境智游-扎染.png"));
                default -> { }
            }
        });
        if (stage == Stage.DIP) startDye();
        else if (stage != Stage.BIND) prepareCloth(false);
        refresh();
    }

    private void showProcessPhoto() {
        DialogCraftPhotoBinding reference = DialogCraftPhotoBinding.inflate(getLayoutInflater());
        reference.referencePhoto.setImageResource(R.drawable.craft_dye_process);
        reference.referencePhoto.setContentDescription(getString(R.string.dye_process_caption));
        reference.credits.setText(HtmlCompat.fromHtml(getString(R.string.dye_process_credits),
                HtmlCompat.FROM_HTML_MODE_COMPACT));
        reference.credits.setMovementMethod(LinkMovementMethod.getInstance());
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dye_process_caption)
                .setView(reference.getRoot())
                .setPositiveButton(R.string.dye_process_return, null)
                .show();
    }

    private void touchCloth(int knotIndex, float x, float y) {
        if (busy) return;
        if (stage == Stage.UNTIE) {
            if (knotIndex >= 0) untie(knotIndex);
            return;
        }
        if (stage != Stage.BIND) return;
        if (x < 0f || x > 1f || y < 0f || y > 1f) return;
        if (knotIndex < 0 && knots.size() >= MAX_KNOTS) {
            binding.instructions.setText(R.string.dye_limit);
            return;
        }
        float newX = Math.max(DyeCloth.KNOT_MARGIN, Math.min(1f - DyeCloth.KNOT_MARGIN, x));
        float newY = Math.max(DyeCloth.KNOT_MARGIN, Math.min(1f - DyeCloth.KNOT_MARGIN, y));
        for (int i = 0; i < knots.size(); i++) {
            if (i == knotIndex) continue;
            DyeCloth.Knot other = knots.get(i);
            if (Math.hypot(newX - other.x(), newY - other.y()) < MIN_SPACING) {
                binding.instructions.setText(R.string.dye_spacing);
                return;
            }
        }
        if (knotIndex >= 0) {
            DyeCloth.Knot existing = knots.get(knotIndex);
            knots.set(knotIndex, new DyeCloth.Knot(newX, newY, existing.wide()));
        } else {
            CraftFeedback.play(binding.fabric, CraftFeedback.PAPER);
            knots.add(new DyeCloth.Knot(newX, newY, wide));
            tied |= 1 << (knots.size() - 1);
        }
        refresh();
    }

    private void startDye() {
        if (knots.isEmpty()) return;
        stage = Stage.DIP;
        busy = true;
        immersion = deepest = gathered = 0f;
        refresh();
        animate(720, t -> gathered = t, () -> busy = false);
    }

    private void liftCloth() {
        CraftFeedback.play(binding.fabric, CraftFeedback.WATER);
        float from = immersion;
        busy = true;
        refresh();
        animate(950, t -> immersion = from * (1f - t), () -> prepareCloth(true));
    }

    private void prepareCloth(boolean settling) {
        busy = true;
        refresh();
        List<DyeCloth.Knot> pattern = new ArrayList<>(knots);
        DyeCloth material = binding.fabric.clothMaterial();
        DyeExposure exposure = new DyeExposure();
        exposure.restore(binding.fabric.exposure.snapshot());
        float depth = deepest;
        worker.execute(() -> {
            Bitmap rendered = material.render(pattern, depth, exposure);
            runOnUiThread(() -> {
                if (!alive) return;
                dyed = rendered;
                if (settling) {
                    animate(650, t -> gathered = 1f - t, () -> {
                        stage = Stage.UNTIE;
                        busy = false;
                    });
                } else {
                    busy = false;
                    refresh();
                }
            });
        });
    }

    private void untie(int index) {
        if (busy || index < 0 || index >= knots.size() || (tied & (1 << index)) == 0) return;
        CraftFeedback.play(binding.fabric, CraftFeedback.PAPER);
        releasingKnot = index;
        release = 0f;
        tied &= ~(1 << index);
        if (tied == 0) stage = Stage.OPEN;
        busy = true;
        refresh();
        animate(tied == 0 ? 960 : 680, value -> release = value, () -> {
            releasingKnot = -1;
            busy = false;
        });
    }

    private void animate(long duration, FractionUpdate update, Runnable done) {
        animation = new CraftMotion(binding.fabric, duration, t -> {
            update.set(CraftMotion.ease(t));
            redraw();
        }, () -> {
            animation = null;
            done.run();
            refresh();
        });
    }

    private interface FractionUpdate {
        void set(float fraction);
    }

    private void refresh() {
        if (!busy && stage == Stage.OPEN) Passport.earn(this, Passport.Stamp.DYE);
        binding.ties.setVisibility(stage == Stage.BIND ? View.VISIBLE : View.INVISIBLE);
        binding.secondary.setVisibility(stage == Stage.BIND || stage == Stage.OPEN ? View.VISIBLE : View.INVISIBLE);
        binding.secondary.setText(stage == Stage.OPEN ? R.string.dye_restart : R.string.dye_undo);
        binding.secondary.setEnabled(!busy && !knots.isEmpty());
        switch (stage) {
            case BIND -> {
                binding.phase.setText(R.string.dye_phase_bind);
                binding.instructions.setText(getString(R.string.dye_bind_hint, knots.size(), MAX_KNOTS));
                binding.advance.setText(R.string.dye_dip);
            }
            case DIP -> {
                binding.phase.setText(R.string.dye_phase_dip);
                binding.instructions.setText(R.string.dye_dip_hint);
                binding.advance.setText(busy ? R.string.dye_dipping : R.string.dye_auto);
            }
            case UNTIE -> {
                binding.phase.setText(R.string.dye_phase_untie);
                binding.instructions.setText(getString(R.string.dye_untie_hint, Integer.bitCount(tied)));
                binding.advance.setText(R.string.dye_untie_next);
            }
            case OPEN -> {
                binding.phase.setText(R.string.dye_phase_open);
                binding.instructions.setText(R.string.dye_open_hint);
                binding.advance.setText(R.string.dye_save);
            }
        }
        boolean canAdvance = !busy && !knots.isEmpty();
        binding.advance.setEnabled(canAdvance);
        binding.advance.setAlpha(canAdvance ? 1f : .43f);
        redraw();
    }

    private void redraw() {
        binding.fabric.setCloth(knots, tied, dyed, immersion, releasingKnot, release, stage == Stage.DIP,
                stage == Stage.UNTIE || stage == Stage.OPEN,
                !busy && stage != Stage.OPEN, gathered, deepest);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("dyeStage", stage.name());
        state.putInt("dyeTied", tied);
        state.putFloat("dyeDepth", deepest);
        state.putFloatArray("dyeExposure", binding.fabric.exposure.snapshot());
        state.putBoolean("dyeWide", wide);
        float[] points = new float[knots.size() * 3];
        for (int i = 0; i < knots.size(); i++) {
            DyeCloth.Knot knot = knots.get(i);
            points[i * 3] = knot.x();
            points[i * 3 + 1] = knot.y();
            points[i * 3 + 2] = knot.wide() ? 1f : 0f;
        }
        state.putFloatArray("dyeKnots", points);
    }

    private void restore(Bundle state) {
        stage = Stage.valueOf(state.getString("dyeStage", Stage.BIND.name()));
        tied = state.getInt("dyeTied");
        deepest = state.getFloat("dyeDepth", 1f);
        binding.fabric.exposure.restore(state.getFloatArray("dyeExposure"));
        wide = state.getBoolean("dyeWide");
        float[] points = state.getFloatArray("dyeKnots");
        if (points == null) return;
        for (int i = 0; i < points.length; i += 3) {
            knots.add(new DyeCloth.Knot(points[i], points[i + 1], points[i + 2] == 1f));
        }
    }

    private void save(Uri uri) {
        Bitmap image = dyed;
        if (image == null || busy || stage != Stage.OPEN) return;
        busy = true;
        refresh();
        worker.execute(() -> {
            boolean saved = CraftWorks.write(this, CraftWorks.Kind.DYE, uri, image);
            int message = saved ? (uri == null ? R.string.craft_work_saved : R.string.dye_saved)
                    : R.string.craft_work_save_failed;
            runOnUiThread(() -> {
                if (!alive) return;
                busy = false;
                refresh();
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            });
        });
    }

    @Override
    protected void onDestroy() {
        alive = false;
        if (animation != null) animation.cancel();
        worker.shutdown();
        super.onDestroy();
    }
}
