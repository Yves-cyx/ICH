package com.yingjian.feiyi.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.Toast;
import java.util.HashSet;
import java.util.Set;

/** Each activity inherits the owner of the journey that launched it. No session token is stored. */
public final class Passport {
    public enum Stamp {
        READ("初识非遗", "打开一项非遗的图鉴详情", "初识非遗", 0xffa9392a),
        PAPER("剪影生花", "剪出花纹，再展开红纸", "剪影生花", 0xffc0402f),
        DYE("一抹靛蓝", "浸染后解开最后一处扎结", "一抹靛蓝", 0xff295786),
        TYPE("字里乾坤", "排字、刷墨，揭开一张印品", "字里乾坤", 0xff624435),
        GALLERY("博物鉴赏家", "看遍互动展馆的五件藏品", "博物鉴赏", 0xff247269),
        QUIZ("寻见本心", "完成一次非遗人格探索", "寻见本心", 0xff9a6428),
        STAGE("幕后操偶师", "演到水帘洞戏台谢幕", "幕后操偶", 0xff922e42);

        final String title, task, glyphs;
        final int color;
        Stamp(String title, String task, String glyphs, int color) {
            this.title = title;
            this.task = task;
            this.glyphs = glyphs;
            this.color = color;
        }
    }

    private Passport() {}
    static final String OWNER = "journeyOwner";
    private static final String VISITS = "exhibits";

    public static String bookName(String scope) {
        if (scope == null || scope.isEmpty()) scope = "guest";
        // The existing account namespace contains an API URL. Encode path separators as well as '%'.
        return "passport_v1_" + scope.replace("%", "%25").replace("/", "%2F").replace("\\", "%5C");
    }

    static SharedPreferences book(Context context, String scope) {
        return context.getSharedPreferences(bookName(scope), Context.MODE_PRIVATE);
    }

    public static String owner(Activity from) {
        return from instanceof MainActivity main ? main.journeyOwner() : from.getIntent().getStringExtra(OWNER);
    }

    public static Intent next(Activity from, Class<?> target) {
        return new Intent(from, target).putExtra(OWNER, owner(from));
    }

    public static void earn(Activity from, Stamp stamp) {
        String scope = owner(from);
        if (scope == null || scope.isEmpty()) return;
        SharedPreferences book = book(from, scope);
        if (book.contains(stamp.name())) return;
        book.edit().putLong(stamp.name(), System.currentTimeMillis()).putBoolean("new_" + stamp.name(), true).apply();
        Toast.makeText(from, "探索护照已盖章  ·  " + stamp.title, Toast.LENGTH_SHORT).show();
    }

    static void read(Activity from, long id) {
        SharedPreferences prefs = book(from, owner(from));
        Set<String> opened = new HashSet<>(readEntries(prefs));
        var editor = prefs.edit().putLong("seen_" + id, System.currentTimeMillis());
        if (opened.add(Long.toString(id))) editor.putStringSet("read", opened);
        editor.apply();
        earn(from, Stamp.READ);
    }

    static Set<String> readEntries(SharedPreferences prefs) {
        return prefs.getStringSet("read", java.util.Collections.emptySet());
    }

    static Set<String> visits(SharedPreferences book) {
        return book.getStringSet(VISITS, java.util.Collections.emptySet());
    }

    static boolean complete(Set<String> seen, Set<String> exhibits) {
        return !exhibits.isEmpty() && seen.containsAll(exhibits);
    }

    public static void viewed(Activity from, String id, Set<String> exhibits) {
        String scope = owner(from);
        if (scope == null || scope.isEmpty()) return;
        SharedPreferences book = book(from, scope);
        Set<String> seen = new HashSet<>(visits(book));
        if (seen.add(id)) book.edit().putStringSet(VISITS, seen).apply();
        if (complete(seen, exhibits)) earn(from, Stamp.GALLERY);
    }

    static int count(SharedPreferences book) {
        int count = 0;
        for (Stamp stamp : Stamp.values()) if (book.contains(stamp.name())) count++;
        return count;
    }
}
