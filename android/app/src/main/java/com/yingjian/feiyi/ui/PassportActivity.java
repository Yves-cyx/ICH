package com.yingjian.feiyi.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.feature.craft.PaperIntroActivity;
import com.yingjian.feiyi.feature.craft.TieDyeActivity;
import com.yingjian.feiyi.feature.craft.WoodTypeActivity;
import com.yingjian.feiyi.feature.viewer.Exhibit;
import com.yingjian.feiyi.navigation.AppNavigator;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

public final class PassportActivity extends AppCompatActivity {
    private LinearLayout list;
    private SharedPreferences book;
    private boolean showingAlbum;
    private android.graphics.Bitmap seals;
    private String signature="";
    private android.media.SoundPool sound;
    private int stampSound;

    private void editSignature() {
        var field=new android.widget.EditText(this);
        field.setSingleLine();
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(12)});
        field.setHint("可留空，最多十二字");
        field.setText(signature);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("纪念页落款")
                .setView(field).setNegativeButton("取消",null)
                .setPositiveButton("确定",(d,i) -> {
                    signature=field.getText().toString().trim();
                    refresh();
                }).show();
    }

    @Override protected void onDestroy() {
        if(sound!=null) { sound.release(); sound=null; }
        super.onDestroy();
    }
    private android.view.MenuItem toggle;
    private ScrollView scroller;
    private final androidx.activity.result.ActivityResultLauncher<String> save = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.CreateDocument("image/png"),
            uri -> {
                if (uri == null || Passport.count(book) != Passport.Stamp.values().length) return;
                var app = getApplicationContext();
                long[] dates = dates();
                String name=signature;
                new Thread(() -> {
                    boolean ok = false;
                    var image = android.graphics.Bitmap.createBitmap(1080,1530,android.graphics.Bitmap.Config.ARGB_8888);
                    StampAlbum.drawPage(new Canvas(image), dates,seals,name);
                    try (var stream = app.getContentResolver().openOutputStream(uri)) {
                        ok = stream != null && image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream);
                    } catch (java.io.IOException | SecurityException e) { ok = false; }
                    finally { image.recycle(); }
                    String message = ok ? "已保存七印纪念页" : "保存失败，请换个位置重试";
                    runOnUiThread(() -> android.widget.Toast.makeText(app,message,android.widget.Toast.LENGTH_SHORT).show());
                }, "album-export").start();
            });

    private long[] dates() {
        return Arrays.stream(Passport.Stamp.values()).mapToLong(s -> book.getLong(s.name(),0)).toArray();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("album",showingAlbum);
        state.putString("signature",signature);
    }
    private final SimpleDateFormat date = new SimpleDateFormat("yyyy.MM.dd  HH:mm", Locale.CHINA);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(state!=null) signature=state.getString("signature","");
        seals=android.graphics.BitmapFactory.decodeResource(getResources(),R.drawable.profile_seals);
        if(getSharedPreferences("craft",0).getBoolean("audio",true)) {
            sound=new android.media.SoundPool.Builder().setMaxStreams(2).build();
            stampSound=sound.load(this,R.raw.craft10_seal,1);
        }
        book = Passport.book(this, Passport.owner(this));
        LinearLayout page = column();
        page.setFitsSystemWindows(true);
        MaterialToolbar bar = new MaterialToolbar(this);
        bar.setTitle("非遗探索护照");
        bar.setNavigationIcon(R.drawable.ic_back);
        bar.setNavigationContentDescription(R.string.back);
        bar.setNavigationOnClickListener(view -> finish());
        page.addView(bar, -1, dp(56));
        showingAlbum = state != null && state.getBoolean("album");
        toggle = bar.getMenu().add("纪念册").setOnMenuItemClickListener(item -> { barToggle(); return true; });
        scroller = new ScrollView(this);
        setup(page);
    }

    private void barToggle() {
            showingAlbum = !showingAlbum;
            scroller.scrollTo(0,0);
            refresh();
            list.setCameraDistance(dp(3000));
            list.setPivotX(showingAlbum ? 0 : list.getWidth());
            list.setRotationY(showingAlbum ? -75 : 75);
            list.setAlpha(.35f);
            list.animate().alpha(1f).rotationY(0).setDuration(340).start();
    }

    private void setup(LinearLayout page) {
        toggle.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
        list = column();
        list.setPadding(dp(18), dp(8), dp(18), dp(30));
        scroller.addView(list);
        page.addView(scroller, -1, -1);
        setContentView(page);
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        list.removeAllViews();
        toggle.setTitle(showingAlbum ? "看足迹" : "纪念册");
        if (showingAlbum) {
            int missing = Passport.Stamp.values().length - Passport.count(book);
            list.addView(new StampAlbum(this, dates(),seals,signature),-1,-2);
            if (missing == 0) {
                var sign = new com.google.android.material.button.MaterialButton(this,null,
                        com.google.android.material.R.attr.materialButtonOutlinedStyle);
                sign.setText(signature.isEmpty() ? "添加落款" : "修改落款");
                sign.setOnClickListener(v -> editSignature());
                list.addView(sign,-1,-2);
            }
            var action = new com.google.android.material.button.MaterialButton(this);
            action.setText(missing == 0 ? "保存七印纪念页" : "还差 " + missing + " 枚印章  ·  寻找下一站");
            action.setOnClickListener(v -> {
                if (missing == 0) save.launch("遗境智游-七印合璧.png");
                else {
                    showingAlbum = false;
                    refresh();
                    scroller.post(() -> scroller.fullScroll(View.FOCUS_DOWN));
                }
            });
            list.addView(action,-1,-2);
            return;
        }
        int count = Passport.count(book);
        Passport.Stamp[] stops = Passport.Stamp.values();
        String heading = count == stops.length ? "七印合璧" : "已集 " + count + " 枚印章";
        String subtitle = "guest".equals(Passport.owner(this)) ? "访客手记  ·  仅存本机" : "我的手记  ·  仅存本机";
        var cover = new HeritageArt(this,-1,heading,subtitle);
        cover.setContentDescription(heading+"，"+subtitle+"，打开纪念册");
        cover.setOnClickListener(v -> barToggle());
        list.addView(cover,-1,dp(146));
        Arrays.sort(stops, (a,b) -> Long.compare(book.getLong(b.name(), 0), book.getLong(a.name(), 0)));
        int index = 0;
        for (Passport.Stamp stamp : stops) {
            if (index == 0 && count > 0) section("盖章足迹");
            if (index == count) section("下一站");
            row(stamp, index++);
        }
    }

    private void row(Passport.Stamp stamp, int index) {
        long time = book.getLong(stamp.name(), 0);
        boolean earned = time > 0;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), dp(6), dp(9));
        android.util.TypedValue bg = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, bg, true);
        row.setBackgroundResource(bg.resourceId);
        View seal = new View(this) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                c.save();
                c.scale(getWidth()/80f, getHeight()/80f);
                StampAlbum.seal(c,p,stamp,earned,index,seals);
                c.restore();
            }
        };
        row.addView(seal, dp(68), dp(68));
        LinearLayout info = column();
        info.setPadding(dp(14),0,dp(6),0);
        info.addView(label(stamp.title, 17, true));
        String task = stamp.task;
        if (!earned && stamp == Passport.Stamp.GALLERY) {
            task = "还想看看 " + Arrays.stream(Exhibit.values())
                    .filter(e -> !Passport.visits(book).contains(e.assetId)).map(e -> e.label)
                    .collect(java.util.stream.Collectors.joining("、"));
        }
        info.addView(label(earned ? date.format(new Date(time)) + "  ·  " + task : task, 13, false));
        row.addView(info, new LinearLayout.LayoutParams(0,-2,1));
        row.addView(label("›",24,false));
        row.setOnClickListener(v -> open(stamp));
        list.addView(row, -1, -2);
        if (book.getBoolean("new_" + stamp.name(), false)) {
            book.edit().remove("new_" + stamp.name()).apply();
            seal.setAlpha(0f);
            seal.setScaleX(1.45f);
            seal.setScaleY(1.45f);
            seal.animate().scaleX(1).scaleY(1).alpha(1).setStartDelay(110L*index)
                    .withEndAction(() -> {
                        if (!seal.isShown()) return;
                        seal.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                        if (sound!=null) sound.play(stampSound,.63f,.63f,1,0,1f);
                    })
                    .setInterpolator(new android.view.animation.OvershootInterpolator()).setDuration(460).start();
        }
    }

    private void open(Passport.Stamp stamp) {
        switch (stamp) {
            case READ, QUIZ -> {
                setResult(RESULT_OK, new Intent().putExtra("quiz", stamp == Passport.Stamp.QUIZ));
                finish();
            }
            case PAPER -> startActivity(Passport.next(this, PaperIntroActivity.class));
            case DYE -> startActivity(Passport.next(this, TieDyeActivity.class));
            case TYPE -> startActivity(Passport.next(this, WoodTypeActivity.class));
            case STAGE -> AppNavigator.openWaterfall(this);
            case GALLERY -> AppNavigator.openViewer(this, Arrays.stream(Exhibit.values())
                    .map(e -> e.assetId).filter(id -> !Passport.visits(book).contains(id)).findFirst().orElse(null));
        }
    }

    private LinearLayout column() {
        var layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void section(String title) {
        TextView view = label(title, 14, true);
        view.setTextColor(MaterialColors.getColor(view, com.google.android.material.R.attr.colorPrimary));
        view.setPadding(dp(4),dp(20),0,dp(6));
        list.addView(view);
    }

    private TextView label(String text, int size, boolean bold) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(MaterialColors.getColor(v, bold ? com.google.android.material.R.attr.colorOnSurface
                : com.google.android.material.R.attr.colorOnSurfaceVariant));
        if (bold) v.setTypeface(Typeface.create("serif",Typeface.BOLD));
        v.setLineSpacing(dp(3),1);
        return v;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
