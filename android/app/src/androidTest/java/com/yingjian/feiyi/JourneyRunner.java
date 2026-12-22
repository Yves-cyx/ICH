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

import com.yingjian.feiyi.feature.waterfall.WaterfallActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.atomic.AtomicReference;

/** Run only in a disposable test profile. Exercises the production UI, including two touch pointers. */
public final class JourneyRunner extends Instrumentation {
    private Activity screen;
    private long start;
    private boolean exportMovie;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        exportMovie = "yes".equals(arguments.getString("export"));
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            open(WaterfallActivity.class);
            performShow();
            result.putString("stream", "\nPASS waterfall, lessons, replay" + (exportMovie ? ", MP4 export" : ""));
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            try { capture("journey-failed"); } catch (Throwable ignored) {}
            result.putString("stream", "\nFAIL " + android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void open(Class<?> activity) {
        screen = startActivitySync(new Intent(getTargetContext(), activity)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        waitForIdleSync();
        pause(1000);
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
        runOnMainSync(() -> match.set(search(root(), prefix)));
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
        View v = await(prefix, 4500);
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
