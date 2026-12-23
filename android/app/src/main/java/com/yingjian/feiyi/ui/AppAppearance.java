package com.yingjian.feiyi.ui;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import com.yingjian.feiyi.R;

/** Apply the active preference before inflation, including after Android restores a child activity. */
public final class AppAppearance extends Application implements Application.ActivityLifecycleCallbacks {
    @Override public void onCreate() {
        super.onCreate();
        nightMode(getSharedPreferences("member_preferences", MODE_PRIVATE).getString("themeMode", "system"));
        registerActivityLifecycleCallbacks(this);
    }

    // Standard screens use the member accent before inflating their content, without
    // changing any workshop or passport source. Viewer and stage keep their own palettes.
    @Override public void onActivityCreated(Activity activity, Bundle state) {
        if (activity instanceof AppCompatActivity screen && !(activity instanceof MainActivity)
                && !(activity instanceof com.yingjian.feiyi.feature.waterfall.WaterfallActivity)) apply(screen);
    }

    @Override public void onActivityStarted(Activity activity) {}
    @Override public void onActivityResumed(Activity activity) {}
    @Override public void onActivityPaused(Activity activity) {}
    @Override public void onActivityStopped(Activity activity) {}
    @Override public void onActivitySaveInstanceState(Activity activity, Bundle out) {}
    @Override public void onActivityDestroyed(Activity activity) {}

    static String apply(AppCompatActivity activity) {
        var preferences = activity.getSharedPreferences("member_preferences", MODE_PRIVATE);
        String accent = preferences.getString("accentColor", "cinnabar");
        if ("indigo".equals(accent)) activity.getTheme().applyStyle(R.style.ThemeOverlay_Yingjian_Indigo, true);
        else if ("amber".equals(accent)) activity.getTheme().applyStyle(R.style.ThemeOverlay_Yingjian_Amber, true);
        return accent;
    }

    static void nightMode(String mode) {
        int desired = "light".equals(mode) ? AppCompatDelegate.MODE_NIGHT_NO
                : "dark".equals(mode) ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        if (AppCompatDelegate.getDefaultNightMode() != desired) {
            AppCompatDelegate.setDefaultNightMode(desired);
        }
    }
}
