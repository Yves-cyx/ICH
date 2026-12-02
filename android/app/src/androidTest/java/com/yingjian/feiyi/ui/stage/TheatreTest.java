package com.yingjian.feiyi.ui.stage;

import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.MotionEvent;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.yingjian.feiyi.R;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TheatreTest {
    @Test public void draggingLightAndRecreationPreserveThePerformance() throws Exception {
        Instrumentation device = InstrumentationRegistry.getInstrumentation();
        try (ActivityScenario<TheatreActivity> scene = ActivityScenario.launch(TheatreActivity.class)) {
            device.waitForIdleSync();
            Bitmap screenshot = device.getUiAutomation().takeScreenshot();
            assertNotNull(screenshot);
            File preview = new File(device.getTargetContext().getFilesDir(), "theatre-preview.png");
            try (FileOutputStream output = new FileOutputStream(preview)) {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output));
            }
            float[] moved = new float[2];
            scene.onActivity(activity -> {
                TheatreView board = activity.findViewById(R.id.board);
                float w = board.getWidth(), h = board.getHeight();
                assertTrue(w > 0 && h > 0);
                long time = SystemClock.uptimeMillis();
                touch(board, time, MotionEvent.ACTION_DOWN, w * .42f, h * .53f);
                touch(board, time, MotionEvent.ACTION_MOVE, w * .62f, h * .46f);
                touch(board, time, MotionEvent.ACTION_UP, w * .62f, h * .46f);
                moved[0] = board.positionX();
                moved[1] = board.positionY();
                assertTrue(moved[0] > TheatreView.HOME_X);
                assertTrue(moved[1] < TheatreView.HOME_Y);
                activity.findViewById(R.id.flip).performClick();
                activity.findViewById(R.id.lamp).performClick();
                assertFalse(board.isLit());
                assertTrue(board.isReversed());
            });
            scene.recreate();
            scene.onActivity(activity -> {
                TheatreView board = activity.findViewById(R.id.board);
                assertFalse(board.isLit());
                assertTrue(board.isReversed());
                activity.findViewById(R.id.lamp).performClick();
                assertTrue(board.isLit());
                assertEquals(moved[0], board.positionX(), .001f);
                assertEquals(moved[1], board.positionY(), .001f);
                activity.findViewById(R.id.pose).performClick();
                activity.findViewById(R.id.reset).performClick();
                assertFalse(board.isReversed());
                assertEquals(TheatreView.HOME_X, board.positionX(), .001f);
                assertEquals(TheatreView.HOME_Y, board.positionY(), .001f);
            });
        }
    }

    private static void touch(TheatreView board, long down, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        try { assertTrue(board.dispatchTouchEvent(event)); }
        finally { event.recycle(); }
    }
}
