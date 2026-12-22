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
    private final SimpleDateFormat date = new SimpleDateFormat("yyyy.MM.dd", Locale.CHINA);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        book = Passport.book(this, Passport.owner(this));
        LinearLayout page = column();
        page.setFitsSystemWindows(true);
        MaterialToolbar bar = new MaterialToolbar(this);
        bar.setTitle("非遗探索护照");
        bar.setNavigationIcon(R.drawable.ic_back);
        bar.setNavigationContentDescription(R.string.back);
        bar.setNavigationOnClickListener(view -> finish());
        page.addView(bar, -1, dp(56));
        ScrollView scroller = new ScrollView(this);
        list = column();
        list.setPadding(dp(18), dp(8), dp(18), dp(30));
        scroller.addView(list);
        page.addView(scroller, -1, -1);
        setContentView(page);
    }

    @Override protected void onResume() {
        super.onResume();
        list.removeAllViews();
        int count = Passport.count(book);
        Passport.Stamp[] stops = Passport.Stamp.values();
        String heading = count == stops.length ? "七印合璧" : "已集 " + count + " 枚印章";
        String subtitle = "guest".equals(Passport.owner(this)) ? "访客手记  ·  仅存本机" : "我的手记  ·  仅存本机";
        list.addView(new HeritageArt(this, -1, heading, subtitle), -1, dp(136));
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
                c.rotate(earned ? (index % 2 == 0 ? -8 : 6) : 0, 40, 40);
                p.setColor(earned ? stamp.color : 0x66897b68);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.6f);
                c.drawRoundRect(5,5,75,75,10,10,p);
                p.setStrokeWidth(1);
                c.drawRoundRect(9,9,71,71,7,7,p);
                p.setStyle(Paint.Style.FILL);
                p.setTextSize(26);
                p.setTypeface(Typeface.create("serif", Typeface.BOLD));
                p.setTextAlign(Paint.Align.CENTER);
                for (int i=0; i<4; i++) {
                    c.drawText(stamp.glyphs,i,i+1,i<2 ? 54 : 26,26 + i%2*28 - (p.ascent()+p.descent())/2,p);
                }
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
