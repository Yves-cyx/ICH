package com.yingjian.feiyi.feature.craft;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import com.yingjian.feiyi.ui.Passport;
import android.text.method.LinkMovementMethod;
import android.view.MenuItem;
import android.view.View;
import android.widget.GridLayout;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ImageView;

import androidx.appcompat.app.AlertDialog;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.text.HtmlCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.databinding.ActivityWoodTypeBinding;
import com.yingjian.feiyi.databinding.DialogCraftPhotoBinding;
import com.yingjian.feiyi.feature.craft.WoodTypeView.Stage;

import java.io.IOException;
import java.io.File;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class WoodTypeActivity extends AppCompatActivity {
    @Override public void finish() {
        super.finish();
        overridePendingTransition(com.yingjian.feiyi.R.anim.craft_return,
                com.yingjian.feiyi.R.anim.craft_depart);
    }

    private static final String DRAWER = "山水風月";
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private final WorkshopPoster poster = new WorkshopPoster(this,CraftWorks.Kind.TYPE,R.id.printing_bench);
    private final ActivityResultLauncher<String> saveDocument = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("image/png"), uri -> {
                if (uri != null) save(uri);
            });
    private final float[] ink = new float[WoodTypeView.CAPACITY];
    private ActivityWoodTypeBinding binding;
    private Stage stage = Stage.COMPOSE;
    private final ArrayList<WoodGlyph> letters = new ArrayList<>();
    private PoemLine line;
    private MenuItem lineMenu,formatMenu;
    private int capacity=8,paperTone,inkTone;
    private boolean horizontal;
    private String signature = "";
    private boolean busy;
    private boolean hasInk;
    private CraftMotion animation;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityWoodTypeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.yingjian.feiyi.ui.Guide.attach(this, binding.toolbar, "木活字印刷");
        CraftFeedback.bind(this, binding.toolbar, binding.printingBench);
        if (state != null) {
            capacity=state.getInt("capacity",8);
            horizontal=state.getBoolean("horizontal");
            paperTone=state.getInt("paperTone");
            inkTone=state.getInt("inkTone");
            binding.printingBench.sealX=state.getFloat("sealX",77);
            binding.printingBench.sealY=state.getFloat("sealY",400);
            line = PoemLine.find(state.getString("typeLine"));
            ArrayList<String> keys = state.getStringArrayList("typeGlyphKeys");
            if (keys == null) {
                keys = new ArrayList<>();
                for (char key : state.getString("typeLetters", "").toCharArray()) keys.add(String.valueOf(key));
            }
            for (String key : keys) {
                WoodGlyph glyph = readGlyph(key);
                if (glyph != null) letters.add(glyph);
            }
            stage = Stage.valueOf(state.getString("typeStage", Stage.COMPOSE.name()));
            signature = state.getString("typeSignature", "");
            binding.printingBench.setSeal(signature, 1f);
            float[] savedInk = state.getFloatArray("typeInk");
            if (savedInk != null) System.arraycopy(savedInk, 0, ink, 0, ink.length);
            for (float amount : ink) hasInk |= amount > 0f;
        }
        binding.toolbar.setNavigationOnClickListener(view -> finish());
        formatMenu=binding.toolbar.getMenu().add("版式");
        formatMenu.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        formatMenu.setOnMenuItemClickListener(item->{chooseFormat(); return true;});
        lineMenu = binding.toolbar.getMenu().add(R.string.type_choose_line);
        lineMenu.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        lineMenu.setOnMenuItemClickListener(item -> {
            if (stage == Stage.RESULT) chooseSeal();
            else showLinePicker();
            return true;
        });
        binding.toolbar.getMenu().add(R.string.type_photo_title)
                .setOnMenuItemClickListener(item -> {
                    showReference();
                    return true;
                })
                .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_IF_ROOM);
        populateDrawer();
        binding.printingBench.setInkListener(this::brush);
        binding.printingBench.setSwapListener(this::swap);
        binding.printingBench.setRevealListener(progress -> {
            if (!busy && stage == Stage.COVERED) {
                animate(Stage.RESULT, Math.max(420L, (long) (1600L * (1 - progress))), (float) progress);
            }
        });
        binding.typeAdvance.setOnClickListener(view -> advance());
        binding.typeSecondary.setOnClickListener(view -> secondary());
        binding.typeEdit.setOnClickListener(view -> returnTo(Stage.COMPOSE));
        refresh();
    }

    private void populateDrawer() {
        for (int i = 0; i < DRAWER.length(); i++) {
            String letter = DRAWER.substring(i, i + 1);
            MaterialButton key = new MaterialButton(this);
            key.setText(letter);
            key.setTextSize(19f);
            key.setTypeface(WoodTypeView.TYPEFACE);
            key.setTextColor(ColorStateList.valueOf(0xff553725));
            key.setBackgroundTintList(ColorStateList.valueOf(0xffe4d2bc));
            key.setCornerRadius(dp(4));
            key.setInsetTop(dp(3));
            key.setInsetBottom(dp(3));
            key.setPadding(0, 0, 0, 0);
            key.setMinWidth(0);
            key.setMinimumWidth(0);
            GridLayout.LayoutParams size = new GridLayout.LayoutParams(
                    GridLayout.spec(0), GridLayout.spec(i, 1f));
            size.width = 0;
            size.height = dp(46);
            size.setMargins(dp(2), 0, dp(2), 0);
            key.setOnClickListener(view -> {
                addGlyph(new WoodGlyph(letter, letter, null));
            });
            binding.typeDrawer.addView(key, size);
        }
        MaterialButton write = new MaterialButton(this);
        write.setCornerRadius(dp(10));
        write.setBackgroundTintList(ColorStateList.valueOf(0xff953825));
        write.setTextColor(0xfffff3db);
        write.setText(R.string.type_handwriting);
        write.setOnClickListener(view -> showWritingPad());
        addDrawerAction(write, 0);
        MaterialButton library = new MaterialButton(this);
        library.setCornerRadius(dp(10));
        library.setBackgroundTintList(ColorStateList.valueOf(0x19ffedcb));
        library.setTextColor(0xffffdfa3);
        library.setText(R.string.type_my_glyphs);
        library.setOnClickListener(view -> showGlyphs());
        glyphLibrary=library;
        addDrawerAction(library, 2);
        updateGlyphCount();
    }

    private void addDrawerAction(MaterialButton action, int column) {
        GridLayout.LayoutParams size = new GridLayout.LayoutParams(
                GridLayout.spec(1), GridLayout.spec(column, 2, 1f));
        size.width = 0;
        size.setMargins(dp(2), 0, dp(2), 0);
        binding.typeDrawer.addView(action, size);
    }

    private void addGlyph(WoodGlyph glyph) {
        if (stage != Stage.COMPOSE || letters.size() >= slotCount()) return;
        letters.add(glyph);
        CraftFeedback.play(binding.printingBench, CraftFeedback.WOOD);
        refresh();
    }

    private int slotCount() { return line == null ? capacity : line.text().length(); }

    private android.widget.Spinner choice(LinearLayout root,String title,String[] items,int selected) {
        android.widget.TextView label=new android.widget.TextView(this);
        label.setText(title);
        root.addView(label);
        android.widget.Spinner list=new android.widget.Spinner(this);
        list.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,items));
        list.setSelection(selected);
        root.addView(list,new LinearLayout.LayoutParams(-1,dp(48)));
        return list;
    }

    private void chooseFormat() {
        if(busy || stage!=Stage.COMPOSE)return;
        LinearLayout form=new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(23),dp(12),dp(23),dp(8));
        int min=Math.max(1,letters.size());
        String[] sizes=new String[WoodTypeView.CAPACITY-min+1];
        for(int i=0;i<sizes.length;i++)sizes[i]=(min+i)+" 格";
        android.widget.Spinner size=line==null ? choice(form,"字数",sizes,capacity-min):null;
        android.widget.Spinner order=choice(form,"成品阅读顺序",new String[]{"竖排 · 从右往左","横排 · 从左往右"},horizontal?1:0);
        android.widget.Spinner stock=choice(form,"纸色",new String[]{"本白宣","洒金笺","青瓷笺"},paperTone);
        android.widget.Spinner pigment=choice(form,"墨色",new String[]{"松烟墨","朱砂","靛青"},inkTone);
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);
        scroll.addView(form);
        new MaterialAlertDialogBuilder(this).setTitle("印版与纸墨").setView(scroll)
                .setPositiveButton("排版",(d,i)->{
                    if(size!=null)capacity=min+size.getSelectedItemPosition();
                    horizontal=order.getSelectedItemPosition()==1;
                    paperTone=stock.getSelectedItemPosition();
                    inkTone=pigment.getSelectedItemPosition();
                    refresh();
                }).setNegativeButton(android.R.string.cancel,null).show();
    }

    private boolean canStartInking() {
        return line == null ? !letters.isEmpty() : letters.size() == slotCount();
    }

    private String nextCharacter() {
        return line.text().substring(letters.size(), letters.size() + 1);
    }

    private void showLinePicker() {
        CharSequence[] labels = new CharSequence[PoemLine.OPTIONS.length + 1];
        labels[0] = getText(R.string.type_line_free);
        for (int i = 0; i < PoemLine.OPTIONS.length; i++) {
            PoemLine option = PoemLine.OPTIONS[i];
            labels[i + 1] = getString(R.string.type_line_option, option.text(), option.title(),
                    option.period(), option.author());
        }
        new MaterialAlertDialogBuilder(this).setTitle(R.string.type_line_picker_title)
                .setItems(labels, (dialog, index) -> chooseLine(index == 0 ? null : PoemLine.OPTIONS[index - 1]))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void chooseLine(PoemLine next) {
        if (next == line || stage != Stage.COMPOSE || busy) return;
        if (letters.isEmpty()) {
            line = next;
            refresh();
            return;
        }
        new MaterialAlertDialogBuilder(this).setTitle(R.string.type_line_switch_title)
                .setMessage(R.string.type_line_switch_body)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.type_line_switch_confirm, (dialog, which) -> {
                    letters.clear();
                    line = next;
                    refresh();
                }).show();
    }

    private File glyphDirectory() { return new File(getFilesDir(), "wood-glyphs"); }

    private WoodGlyph readGlyph(String key) {
        if (key.length() == 1) return new WoodGlyph(key, key, null);
        Bitmap image = BitmapFactory.decodeFile(new File(glyphDirectory(), key).getPath());
        return image == null ? null : new WoodGlyph(key, getString(R.string.type_handwritten_glyph), image);
    }

    private void showWritingPad() {
        if (letters.size() >= slotCount()) return;
        HandwritingPad pad = new HandwritingPad(this);
        FrameLayout panel = new FrameLayout(this);
        panel.addView(pad, new FrameLayout.LayoutParams(-1, dp(260)));
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(line == null ? getString(R.string.type_handwriting)
                        : getString(R.string.type_line_write, nextCharacter()))
                .setView(panel)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.type_undo_stroke, null)
                .setPositiveButton(R.string.type_make_glyph, null)
                .show();
        Runnable update = () -> {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(pad.hasStrokes());
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(pad.hasStrokes());
        };
        pad.onChange(update);
        update.run();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> pad.undo());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            Bitmap image = pad.glyph();
            try {
                File file = CraftWorks.storePng(glyphDirectory(), "glyph", image);
                updateGlyphCount();
                addGlyph(new WoodGlyph(file.getName(), getString(R.string.type_handwritten_glyph), image));
                dialog.dismiss();
            } catch (IOException error) {
                image.recycle();
                Toast.makeText(this, R.string.craft_work_save_failed, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateGlyphCount() {
        int count=CraftWorks.images(glyphDirectory()).length;
        glyphLibrary.setText(getString(R.string.type_my_glyphs)+(count==0 ? "" : " · "+count));
    }

    private MaterialButton glyphLibrary;

    private void showGlyphs() {
        File[] files = CraftWorks.images(glyphDirectory());
        if (files.length == 0) {
            Toast.makeText(this, R.string.type_glyphs_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        android.widget.GridView grid = new android.widget.GridView(this);
        grid.setNumColumns(4);
        grid.setPadding(dp(16),dp(8),dp(16),dp(8));
        grid.setHorizontalSpacing(dp(6));
        grid.setVerticalSpacing(dp(6));
        grid.setStretchMode(android.widget.GridView.STRETCH_COLUMN_WIDTH);
        grid.setAdapter(new android.widget.BaseAdapter() {
            final android.util.LruCache<String,Bitmap> thumbs = new android.util.LruCache<>(40);
            public int getCount(){return files.length;}
            public File getItem(int i){return files[i];}
            public long getItemId(int i){return i;}
            public View getView(int i, View convert, android.view.ViewGroup parent){
                ImageView cell=convert instanceof ImageView ? (ImageView)convert : new ImageView(parent.getContext());
                cell.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1,dp(72)));
                cell.setScaleType(ImageView.ScaleType.FIT_CENTER);
                cell.setPadding(dp(7),dp(7),dp(7),dp(7));
                cell.setBackgroundColor(0xfff4dbaf);
                cell.setColorFilter(0xff401e11,android.graphics.PorterDuff.Mode.SRC_IN);
                Bitmap thumb=thumbs.get(files[i].getName());
                if(thumb==null){
                    thumb=CraftWorks.decodeImage(files[i],128);
                    if(thumb!=null)thumbs.put(files[i].getName(),thumb);
                }
                cell.setImageBitmap(thumb);
                cell.setContentDescription(getString(R.string.type_glyph_number,i+1));
                return cell;
            }
        });
        FrameLayout wrap=new FrameLayout(this);
        wrap.addView(grid,new FrameLayout.LayoutParams(-1,dp(Math.min(4,(files.length+3)/4)*78+16)));
        boolean full=letters.size()>=slotCount();
        AlertDialog dialog = new MaterialAlertDialogBuilder(this).setTitle(R.string.type_my_glyphs)
                .setMessage(full?"选择一个字，再指定要替换的位置。":"轻点木字，放入下一格。")
                .setView(wrap).setNegativeButton(android.R.string.cancel,null).create();
        grid.setOnItemClickListener((parent,v,index,id)->{
            WoodGlyph glyph=readGlyph(files[index].getName());
            if(glyph==null) {
                Toast.makeText(this,R.string.craft_work_read_failed,Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
            if(!full){addGlyph(glyph);return;}
            String[] slots=new String[letters.size()];
            for(int i=0;i<slots.length;i++)slots[i]="第 "+(i+1)+" 字  ·  "+letters.get(i).label();
            new MaterialAlertDialogBuilder(this).setTitle("替换哪一字？").setItems(slots,(d,i)->{
                letters.set(i,glyph);
                CraftFeedback.play(binding.printingBench,CraftFeedback.WOOD);
                refresh();
            }).setNegativeButton(android.R.string.cancel,null).show();
        });
        dialog.show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showReference() {
        DialogCraftPhotoBinding reference = DialogCraftPhotoBinding.inflate(getLayoutInflater());
        reference.referencePhoto.setImageResource(R.drawable.craft_type_photo);
        reference.referencePhoto.setContentDescription(getString(R.string.type_photo_title));
        reference.credits.setText(HtmlCompat.fromHtml(getString(R.string.type_photo_credits),
                HtmlCompat.FROM_HTML_MODE_COMPACT));
        reference.credits.setMovementMethod(LinkMovementMethod.getInstance());
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.type_photo_title)
                .setView(reference.getRoot())
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void advance() {
        if (busy) return;
        switch (stage) {
            case COMPOSE -> {
                if (canStartInking()) {
                    stage = Stage.INK;
                    refresh();
                }
            }
            case INK -> {
                if (hasInk) animate(Stage.COVERED, 1550);
            }
            case COVERED -> animate(Stage.RESULT, 1600);
            case RESULT -> CraftWorks.chooseDestination(this, () -> save(null),
                    () -> saveDocument.launch(getString(R.string.type_export_name)),poster::choose);
        }
    }

    private void secondary() {
        if (busy) return;
        switch (stage) {
            case COMPOSE -> {
                if (!letters.isEmpty()) letters.remove(letters.size() - 1);
                refresh();
            }
            case INK -> {
                busy = true;
                refresh();
                animation = new CraftMotion(binding.printingBench, 1350,
                        t -> binding.printingBench.inkPass(t), () -> {
                    Arrays.fill(ink, 0, letters.size(), 1f);
                    hasInk = true;
                    animation = null;
                    busy = false;
                    refresh();
                });
            }
            case RESULT -> returnTo(Stage.INK);
            case COVERED -> { }
        }
    }

    private void chooseSeal() {
        if (busy) return;
        EditText input = new EditText(this);
        input.setSingleLine();
        input.setHint(R.string.type_seal_hint);
        input.setText(signature.isEmpty() ? getString(R.string.type_default_seal) : signature);
        input.selectAll();
        FrameLayout container = new FrameLayout(this);
        container.setPadding(dp(24), dp(6), dp(24), 0);
        container.addView(input);
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.type_seal_title)
                .setView(container)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.type_seal_press, null);
        if (!signature.isEmpty()) builder.setNeutralButton(R.string.type_seal_remove, (d, which) -> {
            signature = "";
            binding.printingBench.setSeal("", 1f);
            refresh();
        });
        AlertDialog dialog = builder.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String value = input.getText().toString().trim();
            if (!value.matches("[\\p{L}\\p{Nd}]{1,4}")) {
                input.setError(getString(R.string.type_seal_hint));
                return;
            }
            dialog.dismiss();
            signature = value;
            busy = true;
            refresh();
            binding.printingBench.setSeal(value, 0f);
            animation = new CraftMotion(binding.printingBench, 830,
                    t -> binding.printingBench.setSeal(value, t), () -> {
                animation = null;
                busy = false;
                refresh();
            });
        });
    }

    private void returnTo(Stage next) {
        if (busy) return;
        stage = next;
        signature = "";
        binding.printingBench.setSeal("", 1f);
        Arrays.fill(ink, 0f);
        hasInk = false;
        refresh();
    }

    private void swap(int from, int to) {
        if (stage != Stage.COMPOSE || busy || from == to) return;
        Collections.swap(letters, from, to);
        CraftFeedback.play(binding.printingBench, CraftFeedback.WOOD);
        refresh();
        binding.printingBench.announceForAccessibility(getString(R.string.type_swap_done,
                letters.get(to).label(), letters.get(from).label()));
    }

    private void brush(int slot, float amount) {
        ink[slot] = Math.min(1f, ink[slot] + amount);
        if (!hasInk && ink[slot] > 0f) {
            hasInk = true;
            binding.typeAdvance.setEnabled(true);
        }
    }

    private void animate(Stage next, long duration) {
        animate(next, duration, 0f);
    }

    private void animate(Stage next, long duration, float from) {
        CraftFeedback.play(binding.printingBench, next==Stage.RESULT ? CraftFeedback.ROLL : CraftFeedback.PAPER);
        stage = next;
        busy = true;
        refresh();
        redraw(from);
        animation = new CraftMotion(binding.printingBench, duration,
                t -> redraw(from + (1 - from) * CraftMotion.ease(t)), () -> {
            if(next==Stage.RESULT) CraftFeedback.play(binding.printingBench,CraftFeedback.BLOOM);
            animation = null;
            busy = false;
            refresh();
        });
    }

    private void refresh() {
        if (!busy && stage == Stage.RESULT) Passport.earn(this, Passport.Stamp.TYPE);
        boolean composing = stage == Stage.COMPOSE;
        formatMenu.setVisible(composing);
        formatMenu.setEnabled(!busy);
        lineMenu.setVisible(composing || stage == Stage.RESULT);
        lineMenu.setEnabled(!busy);
        lineMenu.setTitle(composing ? R.string.type_choose_line : R.string.type_seal_title);
        binding.typeDrawer.setVisibility(composing ? View.VISIBLE : View.GONE);
        for (int i = 0; i < binding.typeDrawer.getChildCount(); i++) {
            View key = binding.typeDrawer.getChildAt(i);
            key.setVisibility(i < DRAWER.length() && line != null ? View.GONE : View.VISIBLE);
            key.setEnabled(key == glyphLibrary || letters.size() < slotCount());
        }
        binding.typeSecondary.setVisibility(stage == Stage.COVERED ? View.GONE : View.VISIBLE);
        binding.typeEdit.setVisibility(stage == Stage.INK || stage == Stage.RESULT ? View.VISIBLE : View.GONE);
        binding.typeEdit.setEnabled(!busy);
        binding.typeSecondary.setEnabled(!busy && (!composing || !letters.isEmpty()));
        binding.typeAdvance.setEnabled(!busy && (!composing || canStartInking())
                && (stage != Stage.INK || hasInk));
        binding.typeEdit.setText(R.string.type_edit);
        switch (stage) {
            case COMPOSE -> {
                if (line == null) {
                    binding.typePhase.setText(horizontal?"横排木字":"竖排木字");
                    binding.typeHint.setText(getString(R.string.type_compose_hint, letters.size(), slotCount()));
                } else {
                    binding.typePhase.setText(getString(R.string.type_line_card_title, line.title()));
                    binding.typeHint.setText(canStartInking()
                            ? getString(R.string.type_line_ready, line.text(), slotCount())
                            : getString(R.string.type_line_next, line.text(),
                                    letters.size() + 1, slotCount(), nextCharacter()));
                }
                binding.typeAdvance.setText(R.string.type_start_ink);
                binding.typeSecondary.setText(R.string.type_undo);
            }
            case INK -> {
                binding.typePhase.setText(R.string.type_phase_ink);
                binding.typeHint.setText(R.string.type_ink_hint);
                binding.typeAdvance.setText(R.string.type_press);
                binding.typeSecondary.setText(R.string.type_even_ink);
            }
            case COVERED -> {
                binding.typePhase.setText(R.string.type_phase_press);
                binding.typeHint.setText(R.string.type_press_hint);
                binding.typeAdvance.setText(R.string.type_lift);
            }
            case RESULT -> {
                binding.typePhase.setText(R.string.type_phase_result);
                binding.typeHint.setText((horizontal?"从左往右读。":"从右列往左读。")+"点「落款」盖印，拖动印章可调整位置。");
                binding.typeAdvance.setText(R.string.type_save);
                binding.typeSecondary.setText(R.string.type_ink_again);
            }
        }
        redraw(1f);
    }

    private void redraw(float progress) {
        binding.printingBench.format(horizontal,paperTone,inkTone);
        binding.printingBench.show(stage,letters,ink,progress,slotCount());
    }

    private void save(Uri uri) {
        if (busy || stage != Stage.RESULT) return;
        Bitmap print = binding.printingBench.renderPrint();
        busy = true;
        refresh();
        writer.execute(() -> {
            boolean success;
            try {
                success = CraftWorks.write(this, CraftWorks.Kind.TYPE, uri, print);
            } finally {
                print.recycle();
            }
            int message = success ? (uri == null ? R.string.craft_work_saved : R.string.type_export_success)
                    : R.string.craft_work_save_failed;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                refresh();
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            });
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        ArrayList<String> keys = new ArrayList<>();
        for (WoodGlyph glyph : letters) keys.add(glyph.key());
        state.putInt("capacity",capacity);
        state.putBoolean("horizontal",horizontal);
        state.putInt("paperTone",paperTone);
        state.putInt("inkTone",inkTone);
        state.putFloat("sealX",binding.printingBench.sealX);
        state.putFloat("sealY",binding.printingBench.sealY);
        state.putStringArrayList("typeGlyphKeys", keys);
        if (line != null) state.putString("typeLine", line.id());
        state.putString("typeStage", stage.name());
        state.putString("typeSignature", signature);
        state.putFloatArray("typeInk", ink.clone());
    }

    @Override
    protected void onDestroy() {
        if (animation != null) {
            animation.cancel();
        }
        writer.shutdown();
        super.onDestroy();
    }
}
