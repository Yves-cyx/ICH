package com.yingjian.feiyi.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.view.View;

import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.yingjian.feiyi.R;
import com.yingjian.feiyi.ui.stage.TheatreActivity;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ExperienceNavigationTest {
    @Test public void theThreeEntriesReturnToExperienceHome() {
        Instrumentation device = InstrumentationRegistry.getInstrumentation();
        Instrumentation.ActivityMonitor monitor = device.addMonitor(TheatreActivity.class.getName(), null, false);
        try (ActivityScenario<MainActivity> scene = ActivityScenario.launch(MainActivity.class)) {
            scene.onActivity(main -> {
                // Exercise navigation in a signed-in UI without requiring a database or API in this test.
                new ViewModelProvider(main).get(FeiyiViewModel.class).signedIn.setValue(true);
                main.findViewById(R.id.tab_stage).performClick();
                main.findViewById(R.id.enter_theatre).performClick();
            });
            Activity theatre = device.waitForMonitorWithTimeout(monitor, 10000);
            assertNotNull(theatre);
            device.waitForIdleSync();
            device.runOnMainSync(() -> theatre.findViewById(R.id.leave).performClick());
            device.waitForIdleSync();
            scene.onActivity(main -> {
                assertTrue(main.findViewById(R.id.enter_theatre).isShown());
                main.findViewById(R.id.enter_gallery).performClick();
                assertTrue(main.findViewById(R.id.gallery_info).isShown());
                main.getOnBackPressedDispatcher().onBackPressed();
                main.findViewById(R.id.enter_create).performClick();
                assertEquals(View.VISIBLE, main.findViewById(R.id.editor).getVisibility());
                main.getOnBackPressedDispatcher().onBackPressed();
                assertTrue(main.findViewById(R.id.enter_theatre).isShown());
            });
        } finally {
            device.removeMonitor(monitor);
        }
    }
}
