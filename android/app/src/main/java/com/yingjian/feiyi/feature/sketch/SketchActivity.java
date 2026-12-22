package com.yingjian.feiyi.feature.sketch;

import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.MenuItem;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.contract.ActivityResultContracts;
import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.databinding.ActivitySketchBinding;
import com.yingjian.feiyi.ui.Passport;

import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;

public final class SketchActivity extends AppCompatActivity {
    private static final int[] COLORS = {0xff252726, 0xffa73320, 0xff1b526d};
    private ActivitySketchBinding ui;
    private InkStore store;
    private InkSheet sheet;
    private String id, openingKey, pendingExport;
    private boolean dirty, restoring;
    private int tool, revision, loading;
    private final Runnable scheduled = this::save;
    private final ActivityResultLauncher<String> createFile = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("image/png"), this::export);

    public static Intent intent(android.app.Activity from, String role, boolean library) {
        return Passport.next(from, SketchActivity.class).putExtra("guide", role).putExtra("library", library);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = ActivitySketchBinding.inflate(getLayoutInflater());
        setContentView(ui.getRoot());
        store = new InkStore(getFilesDir(), Passport.bookName(Passport.owner(this)));
        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
            ui.desk.setOrientation(LinearLayout.HORIZONTAL);
            ui.mat.setLayoutParams(new LinearLayout.LayoutParams(0, -1, .48f));
            ui.panel.setLayoutParams(new LinearLayout.LayoutParams(0, -1, .52f));
        }
        ui.toolbar.setNavigationOnClickListener(v -> finish());
        menu("草稿", this::library, true);
        menu("导出", this::chooseFile, true);
        menu("新建临摹", this::newSheet, false);
        menu("为画题名", this::nameSheet, false);
        menu("删除这张草稿", this::delete, false);
        ui.label.setOnClickListener(v -> nameSheet());
        ui.board.setClipToOutline(true);
        ui.black.setOnClickListener(v -> tool(0));
        ui.red.setOnClickListener(v -> tool(1));
        ui.blue.setOnClickListener(v -> tool(2));
        ui.erase.setOnClickListener(v -> tool(3));
        ui.undo.setOnClickListener(v -> {
            ui.board.saveCurrent();
            sheet.undo();
            ui.board.rebuild();
            changed();
        });
        ui.redo.setOnClickListener(v -> {
            sheet.redo();
            ui.board.rebuild();
            changed();
        });
        ui.warrior.setOnClickListener(v -> role("warrior"));
        ui.scholar.setOnClickListener(v -> role("scholar"));
        ui.lady.setOnClickListener(v -> role("lady"));
        ui.brushWidth.addOnChangeListener((v, value, user) -> tool(tool));
        ui.strength.addOnChangeListener((v, value, user) -> {
            ui.opacityText.setText(getString(R.string.ink_opacity_value, (int)value));
            if (user && sheet != null) {
                sheet.opacity = (int) value;
                ui.board.invalidate();
                changed();
            }
        });
        ui.brushWidth.setValue(state == null ? 8 : state.getFloat("size",8));
        tool(state == null ? 0 : state.getInt("tool",0));
        String old = state == null ? null : state.getString("key");
        pendingExport = state == null ? null : state.getString("export");
        if (old != null) open(old);
        else {
            String initial = state == null ? getIntent().getStringExtra("guide") : state.getString("role");
            bind(InkStore.fresh(), new InkSheet(initial == null ? "scholar" : initial));
            if (state == null && getIntent().getBooleanExtra("library", false)) library();
        }
    }

    private void menu(String title, Runnable callback, boolean visible) {
        ui.toolbar.getMenu().add(title).setOnMenuItemClickListener(v -> {
            if (sheet != null && !restoring) callback.run();
            return true;
        }).setShowAsAction(visible ? MenuItem.SHOW_AS_ACTION_IF_ROOM : MenuItem.SHOW_AS_ACTION_NEVER);
    }

    private void newSheet() {
        save();
        bind(InkStore.fresh(), new InkSheet(sheet == null ? "scholar" : sheet.role));
    }

    private void bind(String key, InkSheet drawing) {
        id = key;
        revision++;
        restoring = dirty = false;
        sheet = drawing;
        ui.board.setEnabled(true);
        ui.board.load(sheet, this::changed);
        if (sheet.title.isEmpty()) sheet.title = roleName() + "习作";
        ui.strength.setValue(sheet.opacity);
        ui.opacityText.setText(getString(R.string.ink_opacity_value, sheet.opacity));
        highlightGuide();
        update();
    }

    private String roleName() {
        return getString("lady".equals(sheet.role) ? R.string.lady :
                "warrior".equals(sheet.role) ? R.string.warrior : R.string.scholar);
    }

    private void tool(int next) {
        tool = next;
        TextView[] all = {ui.black,ui.red,ui.blue,ui.erase};
        for (int i=0; i<all.length; i++) select(all[i], next == i);
        int width = Math.round(ui.brushWidth.getValue());
        ui.widthText.setText(getString(R.string.ink_width_value, width));
        ui.board.brush(COLORS[tool % 3], width, tool == 3);
    }

    private void select(TextView label, boolean active) {
        label.setSelected(active);
        label.setTextColor(MaterialColors.getColor(label, active ? androidx.appcompat.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorOnSurface));
        label.setPaintFlags(active ? label.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG :
                label.getPaintFlags() & ~Paint.UNDERLINE_TEXT_FLAG);
    }

    private void role(String next) {
        if (sheet == null || restoring || next.equals(sheet.role)) return;
        boolean untitled = sheet.title.equals(roleName()+"习作");
        sheet.role = next;
        if (untitled) sheet.title = roleName()+"习作";
        highlightGuide();
        changed();
    }

    private void highlightGuide() {
        select(ui.scholar, "scholar".equals(sheet.role));
        select(ui.warrior, "warrior".equals(sheet.role));
        select(ui.lady, "lady".equals(sheet.role));
        ui.board.invalidate();
    }

    private boolean hasMarks() { return sheet != null && (sheet.canUndo() || sheet.canRedo()); }

    private void update() {
        ui.undo.setEnabled(!restoring && sheet != null && sheet.canUndo());
        ui.redo.setEnabled(!restoring && sheet != null && sheet.canRedo());
        ui.undo.setAlpha(ui.undo.isEnabled() ? 1f : .36f);
        ui.redo.setAlpha(ui.redo.isEnabled() ? 1f : .36f);
        ui.label.setText(restoring ? "正在展开画稿…" : sheet.title + "  ·  " +
                (!hasMarks() ? getString(R.string.ink_title_hint) : dirty ? "正在存稿" : "已存本机"));
    }

    private void changed() {
        revision++;
        dirty = hasMarks();
        update();
        ui.board.removeCallbacks(scheduled);
        if (dirty) ui.board.postDelayed(scheduled, 480);
    }

    private int saving = -1;

    private void save() {
        ui.board.removeCallbacks(scheduled);
        if (!dirty || saving == revision || restoring) return;
        int serial = revision;
        saving = revision;
        String key = id;
        InkSheet drawing = sheet.snapshot();
        InkStore.IO.execute(() -> {
            try {
                store.save(key, drawing);
                runOnUiThread(() -> {
                    if (serial == revision && !isDestroyed()) {
                        dirty = false;
                        update();
                    }
                });
            } catch (IOException | RuntimeException failure) {
                runOnUiThread(() -> {
                    if (serial == revision && !isDestroyed()) {
                        saving = -1;
                        ui.label.setText(R.string.ink_write_error);
                    }
                    toast(getString(R.string.ink_write_error));
                });
            }
        });
    }

    private void library() {
        ui.board.saveCurrent();
        save();
        InkStore.IO.execute(() -> {
            var entries = store.list();
            String[] titles = new String[entries.size()+1];
            titles[0] = "＋  新建临摹";
            var date = new SimpleDateFormat("MM.dd  HH:mm", Locale.CHINA);
            for (int i=0; i<entries.size(); i++) {
                var item = entries.get(i);
                titles[i+1] = item.title()+"   ·   "+date.format(new Date(item.updated()));
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                new MaterialAlertDialogBuilder(this).setTitle("本机临摹草稿")
                        .setItems(titles, (dialog, which) -> {
                            if (which == 0) newSheet();
                            else {
                                String key = entries.get(which-1).key();
                                if (!key.equals(id)) { save(); open(key); }
                            }
                        }).setNegativeButton(R.string.cancel, null).show();
            });
        });
    }

    private void open(String key) {
        openingKey = key;
        restoring = true;
        int seq = ++loading;
        ui.board.setEnabled(false);
        ui.strength.setEnabled(false);
        update();
        InkStore.IO.execute(() -> {
            InkSheet item = null;
            try { item = store.load(key); }
            catch (IOException unreadable) { /* Keep the original on disk. */ }
            InkSheet result = item;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing() || seq != loading) return;
                openingKey = null;
                restoring = false;
                ui.strength.setEnabled(true);
                ui.board.setEnabled(true);
                if (result != null) bind(key, result);
                else {
                    toast("暂时无法打开这张草稿，原文件已保留。");
                    if (sheet == null) newSheet();
                    else update();
                }
            });
        });
    }

    private void nameSheet() {
        if (restoring || sheet == null) return;
        var field = new EditText(this);
        field.setSingleLine();
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(28)});
        field.setText(sheet.title);
        field.selectAll();
        new MaterialAlertDialogBuilder(this).setTitle("为画题名").setView(field)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d,which) -> {
                    String next = field.getText().toString().trim();
                    if (!next.isEmpty()) { sheet.title = next; changed(); }
                }).show();
    }

    private void delete() {
        if (!hasMarks()) { toast("这张画纸还没有存稿。"); return; }
        new MaterialAlertDialogBuilder(this).setTitle("删除本机草稿？")
                .setMessage("「"+sheet.title+"」的笔迹将无法恢复。已导出的图片会保留。")
                .setNegativeButton(R.string.cancel, null).setPositiveButton("删除", (d,index) -> {
                    String key = id;
                    dirty = false;
                    ui.board.removeCallbacks(scheduled);
                    newSheet();
                    InkStore.IO.execute(() -> {
                        try { store.delete(key); }
                        catch (IOException failed) { runOnUiThread(() -> toast("删除失败，请稍后重试。")); }
                    });
                }).show();
    }

    private void chooseFile() {
        ui.board.saveCurrent();
        if (!sheet.canUndo()) { toast(getString(R.string.ink_no_marks)); return; }
        save();
        pendingExport = id;
        createFile.launch(sheet.title.replace("/", "·") + ".png");
    }

    private void export(Uri uri) {
        String key = pendingExport;
        pendingExport = null;
        if (uri == null || key == null) return;
        InkSheet current = Objects.equals(key, id) && sheet != null ? sheet.snapshot() : null;
        InkStore.IO.execute(() -> {
            Bitmap image = null;
            try {
                image = InkBoard.export(current != null ? current : store.load(key));
                try (OutputStream out = getContentResolver().openOutputStream(uri, "w")) {
                    if (out == null || !image.compress(Bitmap.CompressFormat.PNG,100,out))
                        throw new IOException("Export incomplete");
                }
                runOnUiThread(() -> toast("已导出画作，底稿不会出现在图片里。"));
            } catch (IOException | SecurityException | IllegalArgumentException failed) {
                runOnUiThread(() -> toast("导出失败，请换一个保存位置。"));
            } finally { if (image != null) image.recycle(); }
        });
    }

    private void toast(String label) {
        Toast.makeText(getApplicationContext(), label, Toast.LENGTH_SHORT).show();
    }

    @Override protected void onPause() {
        ui.board.saveCurrent();
        save();
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        if (restoring) state.putString("key", openingKey);
        else if (hasMarks()) state.putString("key", id);
        if (sheet != null) state.putString("role", sheet.role);
        state.putString("export", pendingExport);
        state.putInt("tool", tool);
        state.putFloat("size", ui.brushWidth.getValue());
        super.onSaveInstanceState(state);
    }
}
