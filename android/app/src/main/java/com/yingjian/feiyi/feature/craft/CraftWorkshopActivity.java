package com.yingjian.feiyi.feature.craft;

import com.yingjian.feiyi.ui.Passport;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.text.HtmlCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.databinding.ActivityCraftWorkshopBinding;

public final class CraftWorkshopActivity extends AppCompatActivity {
    private String selectedFile;
    private CourtyardView yard;

    @Override protected void onResume(){
        super.onResume();
        yard.collection.reload(yard);
        yard.backToYard();
    }
    @Override protected void onDestroy() {
        yard.collection.close();
        super.onDestroy();
    }

    private final androidx.activity.result.ActivityResultLauncher<String> export =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.CreateDocument("image/png"), uri -> {
                String name = selectedFile;
                selectedFile = null;
                if (uri == null || name == null) return;
                new Thread(() -> {
                    boolean ok = CraftWorks.exportSaved(this, name, uri);
                    runOnUiThread(() -> {
                        if (!isDestroyed() && !isFinishing())
                            android.widget.Toast.makeText(this, ok ? "作品已导出" : "导出失败，请重试",
                                    android.widget.Toast.LENGTH_SHORT).show();
                    });
                }, "work-export").start();
            });

    void exportWork(CraftWorks.SavedWork work) {
        selectedFile = work.file().getName();
        export.launch("遗境智游-" + work.title() + ".png");
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("work_export", selectedFile);
        state.putInt("station",yard.current());
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) selectedFile = state.getString("work_export");
        ActivityCraftWorkshopBinding binding = ActivityCraftWorkshopBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.toolbar.setNavigationOnClickListener(view -> finish());
        binding.toolbar.getMenu().add(R.string.craft_my_works)
                .setOnMenuItemClickListener(item -> {
                    CraftWorks.showLibrary(this);
                    return true;
                }).setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_IF_ROOM);
        WorkshopStage.immersive(this);
        yard=binding.courtyard;
        if(state!=null)yard.setPage(state.getInt("station",1));
        CraftFeedback.bind(this,binding.toolbar,yard);
        binding.toolbar.getMenu().add(R.string.craft_photo_sources).setOnMenuItemClickListener(i->{
            showPhotoSources();return true;
        });
        yard.entrance = station -> {
            if(station==3){CraftWorks.showLibrary(this);return;}
            Class<?> target=switch(station) {
                case 0 -> PaperIntroActivity.class;
                case 1 -> TieDyeActivity.class;
                default -> WoodTypeActivity.class;
            };
            startActivity(Passport.next(this,target));
            overridePendingTransition(R.anim.craft_arrive, R.anim.craft_pass);
        };
    }

    private void showPhotoSources() {
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.craft_photo_sources)
                .setMessage(HtmlCompat.fromHtml(getString(R.string.craft_photo_credits), HtmlCompat.FROM_HTML_MODE_COMPACT))
                .setPositiveButton(android.R.string.ok, null)
                .show();
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) message.setMovementMethod(LinkMovementMethod.getInstance());
    }
}
