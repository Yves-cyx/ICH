package com.yingjian.feiyi;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.yingjian.feiyi.feature.craft.PaperIntroActivity;
import com.yingjian.feiyi.feature.craft.TieDyeActivity;
import com.yingjian.feiyi.feature.craft.WoodTypeActivity;
import com.yingjian.feiyi.feature.viewer.ViewerActivity;
import com.yingjian.feiyi.navigation.ExperienceLinks.Target;
import com.yingjian.feiyi.feature.waterfall.WaterfallActivity;
import com.yingjian.feiyi.ui.MainActivity;
import com.yingjian.feiyi.ui.Passport;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.atomic.AtomicReference;

/** Run only in a disposable test profile. Exercises the production UI, including two touch pointers. */
public final class JourneyRunner extends Instrumentation {
    private Activity screen;
    private long start;
    private boolean exportMovie;
    private boolean orbit, routes, folio, spreads;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        exportMovie = "yes".equals(arguments.getString("export"));
        orbit = "orbit".equals(arguments.getString("flow"));
        routes = "routes".equals(arguments.getString("flow"));
        folio = "folio".equals(arguments.getString("flow"));
        spreads = "spreads".equals(arguments.getString("flow"));
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            open(MainActivity.class);
            if (spreads) {
                int count = inspectSpreads();
                result.putString("stream", "\nPASS " + count + " distinct catalog entries in reading order");
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (folio) {
                checkFolio();
                result.putString("stream", "\nPASS first spread, category reset, interrupted cover, scroll position, five exhibit names");
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (routes) {
                catalogRoutes();
                result.putString("stream", "\nPASS 8 catalog records, 11 experience links, search and return path");
                finish(Activity.RESULT_OK, result);
                return;
            }
            tapId(R.id.tab_stage);
            if (orbit) {
                visit(R.id.open_gallery, ViewerActivity.class);
                rotatePuppet();
                result.putString("stream", "\nPASS gallery, puppet, 36 drags, complete rotation");
            } else {
                visit(R.id.hero, WaterfallActivity.class);
                performShow();
                result.putString("stream", "\nPASS stage from home, stamp, lessons, replay"
                        + (exportMovie ? ", MP4 export" : ""));
            }
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            try { capture("journey-failed"); } catch (Throwable ignored) {}
            result.putString("stream", "\nFAIL " + android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    // Use only normal UI events and the public search field. No writes to app storage or the API.
    private final AtomicReference<Activity> foreground = new AtomicReference<>();
    private final android.app.Application.ActivityLifecycleCallbacks tracker =
            new android.app.Application.ActivityLifecycleCallbacks() {
        @Override public void onActivityResumed(Activity a) { foreground.set(a); }
        @Override public void onActivityCreated(Activity a, Bundle b) {}
        @Override public void onActivityStarted(Activity a) {}
        @Override public void onActivityPaused(Activity a) {}
        @Override public void onActivityStopped(Activity a) {}
        @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
        @Override public void onActivityDestroyed(Activity a) { foreground.compareAndSet(a, null); }
    };

    // A new Android user sees a one-time OS tutorial over the first immersive activity.
    // Ignore every other system window, in particular camera and storage permission dialogs.
    private void dismissFullScreenHint() {
        var automation = getUiAutomation();
        var settings = automation.getServiceInfo();
        int reportIds = android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        if ((settings.flags & reportIds) == 0) {
            settings.flags |= reportIds;
            automation.setServiceInfo(settings);
        }
        var node = automation.getRootInActiveWindow();
        if (node == null || !"android".contentEquals(String.valueOf(node.getPackageName()))) return;
        if (node.findAccessibilityNodeInfosByViewId("android:id/immersive_cling_title").isEmpty()) return;
        var buttons = node.findAccessibilityNodeInfosByViewId("android:id/ok");
        if (buttons.size() == 1 && buttons.get(0).isClickable()) {
            buttons.get(0).performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
            report("Closed Android immersive tutorial");
            pause(450);
        }
    }

    private void waitForScreen(Class<? extends Activity> type) {
        long end = SystemClock.uptimeMillis()+9000;
        do {
            Activity active = foreground.get();
            if (type == WaterfallActivity.class && type.isInstance(active) && !active.hasWindowFocus()) {
                dismissFullScreenHint();
            }
            if (type.isInstance(active) && active.hasWindowFocus() && !active.isDestroyed()) {
                waitForIdleSync();
                pause(500);
                // Returning from the landscape stage can resume a short-lived intermediate
                // instance. Wait for the current, attached window before inspecting any views.
                if (active != foreground.get() || active.isDestroyed() || !active.hasWindowFocus()) continue;
                View window = active.getWindow().getDecorView();
                if (!window.isAttachedToWindow()) continue;
                if (type == MainActivity.class && window.getWidth() > window.getHeight()) continue;
                screen = active;
                return;
            }
            pause(125);
        } while (SystemClock.uptimeMillis() < end);
        throw new AssertionError("Did not reach " + type.getSimpleName() + " from " + foreground.get());
    }

    private View shown(int id) {
        AtomicReference<View> ref = new AtomicReference<>();
        runOnMainSync(() -> {
            View v = screen.findViewById(id);
            if (v != null && v.isShown()) ref.set(v);
        });
        return ref.get();
    }

    private androidx.recyclerview.widget.RecyclerView visibleCatalog() {
        long deadline = SystemClock.uptimeMillis() + 6000;
        while (shown(R.id.items) == null && SystemClock.uptimeMillis() < deadline) pause(100);
        var list = (androidx.recyclerview.widget.RecyclerView) shown(R.id.items);
        if (list == null || list.getChildCount() == 0) throw new AssertionError("No catalog loaded");
        return list;
    }

    private int inspectSpreads() throws Exception {
        var list = visibleCatalog();
        var pages = (androidx.recyclerview.widget.LinearLayoutManager) list.getLayoutManager();
        var entries = new java.util.HashSet<String>();
        for (int i = 0; i < list.getAdapter().getItemCount(); i++) {
            int index = i;
            runOnMainSync(() -> pages.scrollToPositionWithOffset(index, 0));
            pause(540);
            ViewGroup sheet = currentSpread(index);
            for (int j = 0; j < sheet.getChildCount(); j++) {
                View tile = sheet.getChildAt(j);
                String label = String.valueOf(tile.getContentDescription());
                if (!tile.isClickable() || !tile.isShown() || tile.getWidth() == 0 || tile.getHeight() == 0
                        || "null".equals(label) || !entries.add(label))
                    throw new AssertionError("Missing or repeated tile: " + label);
            }
            capture("spread-" + index);
        }
        String count = ((TextView) shown(R.id.count)).getText().toString().trim();
        if (!count.equals(entries.size() + " 项")) throw new AssertionError("Wrong catalog count " + count);
        return entries.size();
    }

    // Run on a phone in portrait, with either opening spread, at normal or enlarged font size.
    private void checkFolio() throws Exception {
        visibleCatalog();
        tapId(R.id.stage);
        tapId(R.id.all);
        var list = (androidx.recyclerview.widget.RecyclerView) shown(R.id.items);
        AtomicReference<ViewGroup> first = new AtomicReference<>();
        runOnMainSync(() -> first.set((ViewGroup) list.getChildAt(0)));
        ViewGroup sheet = first.get();
        if (sheet == null || sheet.getTop() != 0 || sheet.getChildCount() < 5)
            throw new AssertionError("First spread not aligned after filtering");
        for (int i = 0; i < sheet.getChildCount(); i++) {
            if (sheet.getChildAt(i).getBottom() > list.getHeight())
                throw new AssertionError("Caption behind navigation on tile " + i);
        }
        capture("folio-start");
        // Start part-way through a later group. Trigger Back during, then after, the cover motion.
        runOnMainSync(() -> ((androidx.recyclerview.widget.LinearLayoutManager) list.getLayoutManager())
                .scrollToPositionWithOffset(2, -24));
        pause(820);
        for (int delay : new int[]{65, 460}) {
            ViewGroup spread = currentSpread(2);
            if (spread.getTop() != -24) throw new AssertionError("Wrong initial scroll offset");
            View tile = spread.getChildAt(0);
            String title = tile.getContentDescription().toString().split("，")[0];
            runOnMainSync(tile::performClick);
            pause(delay);
            if (shown(R.id.detail_back) == null) throw new AssertionError("Missing detail " + title);
            sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            pause(660);
            ViewGroup back = currentSpread(2);
            if (back.getTop() != -24 || !back.getChildAt(0).getContentDescription().equals(tile.getContentDescription())
                    || back.getAlpha() != 1 || shown(R.id.items).getAlpha() != 1)
                throw new AssertionError("Lost catalog position or visibility for " + title);
        }
        tapId(R.id.tab_profile);
        AtomicReference<Float> firstOpacity = new AtomicReference<>();
        runOnMainSync(() -> {
            screen.findViewById(R.id.tab_discover).performClick();
            ViewGroup content = screen.findViewById(R.id.content);
            firstOpacity.set(content.getChildAt(0).getAlpha());
        });
        if (firstOpacity.get() <= 0) throw new AssertionError("Empty frame when returning to the catalog");
        pause(460);
        if (currentSpread(2).getTop() != -24) throw new AssertionError("Lost position across tabs");
        capture("folio-return");
        tapId(R.id.tab_stage);
        visit(R.id.open_gallery, ViewerActivity.class);
        for (String name : new String[]{"青花瓷", "雕漆", "皮影", "古琴", "景泰蓝"}) {
            TextView view = (TextView) await(name, 3800);
            var layout = view.getLayout();
            if (layout == null || layout.getLineCount() != 1 || layout.getLineEnd(0) != name.length()
                    || layout.getEllipsisCount(0) > 0 || layout.getLineWidth(0) > view.getWidth())
                throw new AssertionError("Clipped exhibit name " + name);
        }
        capture("folio-labels");
    }

    private ViewGroup currentSpread(int index) {
        AtomicReference<ViewGroup> found = new AtomicReference<>();
        runOnMainSync(() -> {
            androidx.recyclerview.widget.RecyclerView list = screen.findViewById(R.id.items);
            if (list != null) found.set((ViewGroup) list.getLayoutManager().findViewByPosition(index));
        });
        if (found.get() == null) throw new AssertionError("Lost spread " + index);
        return found.get();
    }

    private void catalogRoutes() throws Exception {
        var app = screen.getApplication();
        foreground.set(screen);
        app.registerActivityLifecycleCallbacks(tracker);
        try {
            tapId(R.id.search);
            pause(270);
            query("zzz_no_ich_123");
            capture("route-empty");
            if (locate("0 项") == null) throw new AssertionError("Empty query should have zero hits");
            openItem("景德镇手工制瓷");
            link(Target.VIEWER, ViewerActivity.class, "康熙青花人物纹瓶", "vase");
            openItem("白族扎染技艺");
            link(Target.DYE, TieDyeActivity.class, null, "dye");
            openItem("木活字印刷技术");
            link(Target.TYPE, WoodTypeActivity.class, null, "type");
            openItem("蔚县剪纸");
            link(Target.PAPER, PaperIntroActivity.class, null, "paper");
            openItem("古琴艺术");
            link(Target.VIEWER, ViewerActivity.class, "明代潞王制古琴", "guqin");
            openItem("景泰蓝制作技艺");
            link(Target.VIEWER, ViewerActivity.class, "清代掐丝珐琅香炉", "enamel");
            openItem("北京雕漆技艺");
            link(Target.VIEWER, ViewerActivity.class, "乾隆雕漆龙纹盒", "lacquer");
            openItem("中国皮影戏");
            capture("route-shadow-detail");
            link(Target.VIEWER, ViewerActivity.class, "武将皮影", "puppet");
            link(Target.STAGE, MainActivity.class, screen.getString(R.string.lantern_stage), "stage");
            link(Target.CREATE, MainActivity.class, screen.getString(R.string.create_title), "create");
            link(Target.WATERFALL, WaterfallActivity.class, null, "waterfall");
            capture("route-back-detail");
            returnToSearch();
            capture("route-back-search");
            tapId(R.id.search);
            if (shown(R.id.options) == null) throw new AssertionError("Search did not close");
            capture("route-closed");
        } finally {
            app.unregisterActivityLifecycleCallbacks(tracker);
        }
    }

    private String entry;
    private void query(String term) {
        runOnMainSync(() -> {
            android.widget.EditText field = screen.findViewById(R.id.search_query);
            field.setText(term);
            field.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        });
        pause(960);
    }

    private void openItem(String title) throws Exception {
        if (entry != null) returnToSearch();
        entry = title;
        query(title);
        if (entry.equals("景德镇手工制瓷")) capture("route-search");
        long end = SystemClock.uptimeMillis()+5500;
        AtomicReference<View> card = new AtomicReference<>();
        do {
            runOnMainSync(() -> card.set(findCard(root(), title)));
            if (card.get() != null) break;
            pause(130);
        } while (SystemClock.uptimeMillis() < end);
        if (card.get() == null) throw new AssertionError("Missing search result " + title);
        tap(card.get());
        requireDetail();
    }

    private static View findCard(View v, String title) {
        if (!v.isShown()) return null;
        if (v.getContentDescription() != null && v.getContentDescription().toString().startsWith(title+"，")) {
            return v;
        }
        if (v instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = findCard(group.getChildAt(i), title);
                if (child != null) return child;
            }
        }
        return null;
    }

    private void requireDetail() {
        await(entry, 4600);
        if (!(shown(R.id.title) instanceof TextView title) || !entry.contentEquals(title.getText())) {
            throw new AssertionError("Wrong detail for " + entry);
        }
    }

    private void returnToSearch() {
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        pause(650);
        if (!(shown(R.id.search_query) instanceof TextView field) || !entry.contentEquals(field.getText())) {
            throw new AssertionError("Lost search after " + entry);
        }
    }

    private void link(Target target, Class<? extends Activity> activity, String title, String id) throws Exception {
        AtomicReference<View> button = new AtomicReference<>();
        runOnMainSync(() -> button.set(root().findViewById(R.id.experiences_list).findViewWithTag(target)));
        if (button.get() == null) throw new AssertionError("Missing " + target + " for " + entry);
        String scope = Passport.owner(screen);
        tap(button.get());
        waitForScreen(activity);
        if (!scope.equals(Passport.owner(screen))) throw new AssertionError("Wrong account on " + id);
        if (title != null) await(title, 5200);
        if (target == Target.VIEWER) {
            long until = SystemClock.uptimeMillis()+15000;
            while (locate("正在载入") != null && SystemClock.uptimeMillis()<until) pause(180);
            if (locate("模型加载失败") != null || locate("正在载入") != null) {
                throw new AssertionError("Model not ready on " + id);
            }
        }
        capture("route-"+id);
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        pause(720);
        waitForScreen(MainActivity.class);
        requireDetail();
        report("Returned to "+entry+" from "+id);
    }

    private void open(Class<?> activity) {
        screen = startActivitySync(new Intent(getTargetContext(), activity)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        waitForIdleSync();
        pause(1000);
    }

    private void visit(int button, Class<? extends Activity> target) {
        String scope = Passport.owner(screen);
        ActivityMonitor monitor = addMonitor(target.getName(), null, false);
        try {
            tapId(button);
            screen = waitForMonitorWithTimeout(monitor, 8000);
        } finally {
            removeMonitor(monitor);
        }
        if (screen == null) throw new AssertionError("Navigation to " + target.getSimpleName() + " failed");
        waitForIdleSync();
        pause(1200);
        if (screen instanceof WaterfallActivity && !screen.hasWindowFocus()) dismissFullScreenHint();
        if (scope == null || !scope.equals(Passport.owner(screen))) throw new AssertionError("Journey owner lost");
    }

    private void tapId(int id) {
        AtomicReference<View> button = new AtomicReference<>();
        runOnMainSync(() -> {
            View v = screen.findViewById(id);
            if (v != null && v.isShown() && v.isEnabled()) button.set(v);
        });
        if (button.get() == null) throw new AssertionError("Missing control " + id);
        tap(button.get());
    }

    private static View scene(View v) {
        if (!v.isShown()) return null;
        if (v instanceof android.opengl.GLSurfaceView) return v;
        if (v instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View hit = scene(group.getChildAt(i));
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private void rotatePuppet() throws Exception {
        tap("皮影");
        await("武将皮影", 6000);
        long until = SystemClock.uptimeMillis()+15000;
        while (locate("正在载入") != null && SystemClock.uptimeMillis() < until) pause(180);
        if (locate("模型加载失败") != null || locate("正在载入") != null) {
            throw new AssertionError("Puppet model not ready");
        }
        pause(720);
        int[] box = new int[4];
        runOnMainSync(() -> {
            View v = scene(root());
            if (v != null) {
                v.getLocationOnScreen(box);
                box[2] = v.getWidth();
                box[3] = v.getHeight();
            }
        });
        if (box[2] < 200 || box[3] < 200) throw new AssertionError("Model area collapsed");
        float x = (box[0]+box[2]*.52f)/root().getWidth();
        float y = (box[1]+box[3]*.43f)/root().getHeight();
        // The public gesture scale is .009 radians per dp. Send actual independent 10° drags.
        float dx = (float)(Math.PI*2*screen.getResources().getDisplayMetrics().density/(.009*36*root().getWidth()));
        int[] initial = pixels(box), previous = initial;
        double maximum = 0;
        int changes = 0;
        capture("orbit-0");
        for (int i = 1; i <= 36; i++) {
            touch(MotionEvent.ACTION_DOWN, x, y);
            pause(30);
            touch(MotionEvent.ACTION_MOVE, x-dx, y);
            pause(40);
            touch(MotionEvent.ACTION_UP, x-dx, y);
            pause(150);
            int[] now = pixels(box);
            if (difference(previous, now) > .035) changes++;
            double change = difference(initial, now);
            maximum = Math.max(maximum, change);
            if (i%9 == 0) {
                report((10*i)+" degrees, mean RGB delta "+change);
                capture("orbit-"+(10*i));
                String expected = i == 36 ? "正面 ·" : i == 18 ? "背面 ·" : "侧面 ·";
                await(expected, 1000);
            }
            previous = now;
        }
        double finalChange = difference(initial, previous);
        report(changes+" visible steps, maximum "+maximum+", end "+finalChange);
        if (changes != 36 || maximum < .5 || finalChange > Math.max(.35,maximum*.04)) {
            throw new AssertionError("Incomplete model rotation");
        }
    }

    private int[] pixels(int[] box) {
        Bitmap frame = getUiAutomation().takeScreenshot();
        if (frame == null) throw new AssertionError("Frame unavailable");
        Bitmap copy = frame.copy(Bitmap.Config.ARGB_8888, false);
        frame.recycle();
        int[] sample = new int[96*96];
        try {
            for (int i = 0; i < sample.length; i++) {
                sample[i] = copy.getPixel(box[0]+box[2]*(i%96)/96, box[1]+box[3]*(i/96)/96);
            }
        } finally { copy.recycle(); }
        return sample;
    }

    private static double difference(int[] a, int[] b) {
        long delta = 0;
        for (int i = 0; i < a.length; i++) {
            for (int j = 0; j < 24; j += 8) delta += Math.abs(((a[i] >> j)&255)-((b[i] >> j)&255));
        }
        return delta/(a.length*3.0);
    }

    private void performShow() throws Exception {
        // Every gesture goes through Android input dispatch. No scene, time or model shortcuts.
        if (root().getWidth() < root().getHeight()) throw new AssertionError("Expected landscape stage");
        capture("stage-curtain");
        touch(MotionEvent.ACTION_DOWN, .60f, .49f);
        pause(880);
        touch(MotionEvent.ACTION_UP, .60f, .49f);
        await("两指同时", 4500);
        capture("stage-probe");
        touch(MotionEvent.ACTION_DOWN, .43f, .53f);
        touch(MotionEvent.ACTION_POINTER_DOWN | 1 << 8, .43f, .53f, .57f, .53f);
        await("两指向", 3500);
        for (int i = 1; i <= 20; i++) {
            float offset = .014f * i;
            touch(MotionEvent.ACTION_MOVE, .43f-offset, .53f, .57f+offset, .53f);
            pause(40);
        }
        await("一指滑", 4500);
        capture("stage-part");
        touch(MotionEvent.ACTION_POINTER_UP | 1 << 8, .15f, .53f, .85f, .53f);
        for (int i = 1; i <= 16; i++) {
            touch(MotionEvent.ACTION_MOVE, .15f + i*.012f, .53f-i*.021f);
            pause(45);
        }
        pause(750);
        touch(MotionEvent.ACTION_UP, .342f, .194f);
        capture("stage-invite");
        await("回看演出", 22000);
        await("看懂这一招", 5000);
        if (locate("保存到相册") != null) throw new AssertionError("Export before replay");
        String book = Passport.bookName(Passport.owner(screen));
        if (screen.getSharedPreferences(book, Activity.MODE_PRIVATE).getLong(Passport.Stamp.STAGE.name(), 0L) <= 0L) {
            throw new AssertionError("Missing stage stamp");
        }
        capture("stage-finale");
        tap("看懂这一招");
        tap("再看关节");
        capture("stage-joints");
        tap("再看灯影");
        tap("回到谢幕");
        tap("回看演出");
        pause(1300);
        capture("stage-replay");
        await("保存到相册", 75000);
        await("分享", 2500);
        capture("stage-offer");
        if (exportMovie) {
            long before = SystemClock.uptimeMillis();
            tap("保存到相册");
            capture("stage-exporting");
            await("已保存到相册", 240000);
            report("Export took " + (SystemClock.uptimeMillis() - before) + " ms");
            capture("stage-saved");
        }
    }

    private View root() { return screen.getWindow().getDecorView(); }

    private void touch(int action, float... points) {
        int count = points.length / 2;
        MotionEvent.PointerProperties[] types = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            types[i] = new MotionEvent.PointerProperties();
            types[i].id = i;
            types[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = points[i*2] * root().getWidth();
            coords[i].y = points[i*2+1] * root().getHeight();
            coords[i].pressure = coords[i].size = 1;
        }
        long now = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) start = now;
        MotionEvent event = MotionEvent.obtain(start, now, action, count, types, coords,
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        try { sendPointerSync(event); } finally { event.recycle(); }
    }

    private static View search(View v, String label) {
        if (!v.isShown()) return null;
        if (v instanceof TextView t && t.getText().toString().startsWith(label)) return t;
        if (v instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View hit = search(group.getChildAt(i), label);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private View locate(String prefix) {
        AtomicReference<View> match = new AtomicReference<>();
        runOnMainSync(() -> {
            if (routes && foreground.get() instanceof MainActivity active && screen instanceof MainActivity
                    && active.hasWindowFocus()) screen = active;
            match.set(search(root(), prefix));
        });
        return match.get();
    }

    private View await(String prefix, int ms) {
        long until = SystemClock.uptimeMillis()+ms;
        do {
            View found = locate(prefix);
            if (found != null) return found;
            pause(110);
        } while (SystemClock.uptimeMillis() < until);
        throw new AssertionError("Control not visible: " + prefix);
    }

    private void tap(String prefix) {
        tap(await(prefix, 4500));
    }

    private void tap(View v) {
        int[] center = new int[2];
        runOnMainSync(() -> {
            v.getLocationOnScreen(center);
            center[0] += v.getWidth()/2;
            center[1] += v.getHeight()/2;
        });
        float x = center[0]/(float)root().getWidth(), y = center[1]/(float)root().getHeight();
        touch(MotionEvent.ACTION_DOWN, x, y);
        pause(65);
        touch(MotionEvent.ACTION_UP, x, y);
        pause(460);
    }

    private void capture(String name) throws Exception {
        pause(180);
        Bitmap image = getUiAutomation().takeScreenshot();
        if (image == null) throw new AssertionError("No screenshot");
        try (FileOutputStream out = new FileOutputStream(new File(getTargetContext().getCacheDir(), name+".png"))) {
            if (!image.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new AssertionError("PNG failed");
        } finally { image.recycle(); }
        report(name);
    }

    private void report(String label) {
        Bundle log = new Bundle();
        log.putString("stream", "\n" + label);
        sendStatus(0, log);
    }

    private static void pause(long ms) { SystemClock.sleep(ms); }
}
