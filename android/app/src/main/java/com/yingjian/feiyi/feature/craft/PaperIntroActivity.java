package com.yingjian.feiyi.feature.craft;

import com.yingjian.feiyi.ui.Passport;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.yingjian.feiyi.databinding.ActivityPaperIntroBinding;
import com.yingjian.feiyi.databinding.ItemPaperReferenceBinding;

public final class PaperIntroActivity extends AppCompatActivity {
    @Override public void finish() {
        super.finish();
        overridePendingTransition(com.yingjian.feiyi.R.anim.craft_return,
                com.yingjian.feiyi.R.anim.craft_depart);
    }

    private void open(android.content.Intent intent) {
        startActivity(intent);
        overridePendingTransition(com.yingjian.feiyi.R.anim.craft_arrive,com.yingjian.feiyi.R.anim.craft_pass);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ActivityPaperIntroBinding binding = ActivityPaperIntroBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WorkshopStage.immersive(this);
        binding.toolbar.setNavigationOnClickListener(view -> finish());
        binding.sample.showSample(PaperCutPattern.FLOWER);
        binding.startLesson.setOnClickListener(view -> open(Passport.next(this, PaperCutActivity.class)
                .putExtra(PaperCutActivity.EXTRA_LESSON, true)));
        binding.startPaperCut.setOnClickListener(view -> open(Passport.next(this, PaperCutActivity.class)));
        for (PaperCutPattern pattern : PaperCutPattern.values()) {
            ItemPaperReferenceBinding row = ItemPaperReferenceBinding.inflate(
                    getLayoutInflater(), binding.references, false);
            row.thumbnail.showSample(pattern);
            row.patternName.setText(pattern.title);
            row.getRoot().setOnClickListener(view -> open(Passport.next(this, PaperCutActivity.class)
                    .putExtra(PaperCutActivity.EXTRA_REFERENCE, pattern.ordinal())));
            binding.references.addView(row.getRoot());
        }
    }
}
