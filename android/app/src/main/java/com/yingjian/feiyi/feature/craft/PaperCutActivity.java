package com.yingjian.feiyi.feature.craft;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.net.Uri;
import android.os.Bundle;
import com.yingjian.feiyi.ui.Passport;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.yingjian.feiyi.R;
import com.yingjian.feiyi.databinding.ActivityPaperCutBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;

public final class PaperCutActivity extends AppCompatActivity {
    @Override public void finish() {
        super.finish();
        overridePendingTransition(com.yingjian.feiyi.R.anim.craft_return,
                com.yingjian.feiyi.R.anim.craft_depart);
    }

    static final String EXTRA_LESSON = "paper_lesson";
    static final String EXTRA_REFERENCE = "paper_reference";
    private static final int EXPORT_SIZE = 1024;
    private final WorkshopPoster poster = new WorkshopPoster(this,CraftWorks.Kind.PAPER,R.id.paper_canvas);
    private final ActivityResultLauncher<String> saveDocument = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("image/png"), uri -> {
                if (uri != null) export(uri);
            });
    private ActivityPaperCutBinding binding;
    private boolean saving;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityPaperCutBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.yingjian.feiyi.ui.Guide.attach(this, binding.toolbar, "剪纸");
        CraftFeedback.bind(this, binding.toolbar, binding.paperCanvas);
        if (state!=null ? state.containsKey("directions") : !getIntent().getBooleanExtra(EXTRA_LESSON,false)) {
            binding.paperCanvas.freeCut();
            FreePaper free=binding.paperCanvas.free;
            binding.handFold.setOnClickListener(v->free.selectFold(true));
            binding.handCut.setOnClickListener(v->free.selectFold(false));
            binding.resetZoom.setOnClickListener(v->free.resetZoom());
        }
        if (state != null) {
            ArrayList<float[]> cuts = new ArrayList<>();
            int count = state.getInt("cut_count");
            for (int index = 0; index < count; index++) {
                float[] cut = state.getFloatArray("cut_" + index);
                if (cut != null) cuts.add(cut);
            }
            if(binding.paperCanvas.free!=null) {
                binding.paperCanvas.free.restore(state.getIntArray("directions"),cuts,state.getBoolean("unfolded"));
                binding.paperCanvas.free.folding &= state.getBoolean("handFold",true);
            } else binding.paperCanvas.restore(cuts, state.getBoolean("unfolded"),
                    state.getBoolean("lesson"), state.getInt("lesson_folds"));
        } else if (getIntent().getBooleanExtra(EXTRA_LESSON, false)) {
            binding.paperCanvas.startLesson();
        }
        int referenceIndex = getIntent().getIntExtra(EXTRA_REFERENCE, -1);
        PaperCutPattern[] references = PaperCutPattern.values();
        if (referenceIndex >= 0 && referenceIndex < references.length) {
            PaperCutPattern reference = references[referenceIndex];
            binding.reference.setVisibility(View.VISIBLE);
            binding.reference.setText(getString(R.string.paper_reference_name, getString(reference.title)));
            binding.reference.setOnClickListener(view -> showReference(reference));
        }
        binding.toolbar.setNavigationOnClickListener(view -> finish());
        binding.paperCanvas.setListeners(this::renderControls,
                () -> binding.instructions.setText(binding.paperCanvas.isLesson()
                        ? R.string.paper_lesson_retry : R.string.paper_cut_retry));
        binding.undo.setOnClickListener(view -> binding.paperCanvas.undo());
        binding.fold.setOnClickListener(view -> binding.paperCanvas.toggleFold());
        binding.save.setOnClickListener(view -> CraftWorks.chooseDestination(this,
                () -> export(null), () -> saveDocument.launch("遗境智游-剪纸.png"),poster::choose));
        renderControls();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        ArrayList<float[]> cuts = binding.paperCanvas.snapshot();
        if(binding.paperCanvas.free!=null)state.putIntArray("directions",binding.paperCanvas.free.paper.directions());
        if(binding.paperCanvas.free!=null)state.putBoolean("handFold",binding.paperCanvas.free.folding);
        state.putInt("cut_count", cuts.size());
        state.putBoolean("unfolded", binding.paperCanvas.isUnfolded());
        state.putBoolean("lesson", binding.paperCanvas.isLesson());
        state.putInt("lesson_folds", binding.paperCanvas.lessonFolds());
        for (int index = 0; index < cuts.size(); index++) {
            state.putFloatArray("cut_" + index, cuts.get(index));
        }
        super.onSaveInstanceState(state);
    }

    private void renderControls() {
        PaperCutView paper = binding.paperCanvas;
        if (paper.canSave()) Passport.earn(this, Passport.Stamp.PAPER);
        FreePaper free = paper.free;
        binding.foldTools.setVisibility(free==null || free.open ? View.GONE : View.VISIBLE);
        if(free!=null && !free.open) {
            int count=free.paper.count();
            binding.instructions.setText(getString(free.folding?R.string.paper_free_fold:
                    paper.hasCuts()?R.string.paper_free_cut:R.string.paper_start_cut,count));
            binding.handFold.setEnabled(free.canFold());
            binding.handFold.setAlpha(free.canFold()?1:.46f);
            binding.resetZoom.setEnabled(!free.folding && !free.busy());
            binding.resetZoom.setAlpha(free.folding?.42f:1f);
            binding.handCut.setEnabled(!free.busy());
            for(com.google.android.material.button.MaterialButton button:new com.google.android.material.button.MaterialButton[]{binding.handFold,binding.handCut}){
                boolean active=free.folding==(button==binding.handFold);
                button.setTextColor(active?0xff381e0c:0xffffdfa3);
                button.setIconTint(android.content.res.ColorStateList.valueOf(active?0xff381e0c:0xffffdfa3));
                button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(active?0xffffdfa3:0x19ffedcb));
            }
        } else binding.instructions.setText(paper.isUnfolded()?R.string.paper_open_hint:paper.instruction());
        binding.undo.setVisibility(paper.canUndo() || paper.hasCuts() ? View.VISIBLE : View.INVISIBLE);
        binding.undo.setEnabled(paper.canUndo());
        boolean foldReady = paper.canToggleFold();
        binding.fold.setVisibility(foldReady || paper.isUnfolded() || !paper.isLesson()
                ? View.VISIBLE : View.INVISIBLE);
        binding.fold.setEnabled(foldReady);
        binding.fold.setAlpha(foldReady?1:.48f);
        binding.fold.setText(paper.foldLabel());
        binding.save.setVisibility(paper.isUnfolded() ? View.VISIBLE : View.INVISIBLE);
        binding.save.setEnabled(paper.canSave() && !saving);
    }

    private void showReference(PaperCutPattern pattern) {
        FrameLayout panel = new FrameLayout(this);
        PaperCutView sample = new PaperCutView(this, null);
        sample.setContentDescription(getString(pattern.title));
        sample.showSample(pattern);
        int height = (int) (240 * getResources().getDisplayMetrics().density);
        panel.addView(sample, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, height));
        new MaterialAlertDialogBuilder(this)
                .setTitle(pattern.title)
                .setView(panel)
                .setPositiveButton(R.string.paper_reference_continue, null)
                .show();
    }

    private void export(Uri uri) {
        if (saving || !binding.paperCanvas.canSave()) return;
        Path shape = binding.paperCanvas.exportPath();
        FreePaper free = binding.paperCanvas.free;
        Path marks = free == null ? null : new Path(free.paper.creases);
        saving = true;
        renderControls();
        new Thread(() -> {
            int message = writePng(uri, shape, marks)
                    ? (uri == null ? R.string.craft_work_saved : R.string.paper_export_success)
                    : R.string.craft_work_save_failed;
            runOnUiThread(() -> {
                saving = false;
                if (isFinishing() || isDestroyed()) return;
                renderControls();
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            });
        }, "paper-export").start();
    }

    private boolean writePng(Uri uri, Path shape, Path marks) {
        Bitmap bitmap = Bitmap.createBitmap(EXPORT_SIZE, EXPORT_SIZE, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bitmap);
            canvas.translate(EXPORT_SIZE / 2f, EXPORT_SIZE / 2f);
            canvas.scale(476f, 476f);
            new PaperCutRenderer().artwork(canvas, shape, marks);
            return CraftWorks.write(this, CraftWorks.Kind.PAPER, uri, bitmap);
        } finally {
            bitmap.recycle();
        }
    }
}
