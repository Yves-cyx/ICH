package com.yingjian.feiyi.data;

import android.os.Build;
import com.yingjian.feiyi.BuildConfig;

/** Local debug devices can reach the same service through adb reverse tcp:8096 tcp:8096.
 * An explicitly configured URL and all release builds always take precedence. */
public final class ApiEndpoint {
    private ApiEndpoint() {}

    public static String url() {
        return BuildConfig.AUTO_LOCAL_SERVER && !isAndroidEmulator(Build.HARDWARE, Build.PRODUCT)
                ? "http://127.0.0.1:8096/" : BuildConfig.API_URL;
    }

    static boolean isAndroidEmulator(String hardware, String product) {
        return "ranchu".equals(hardware) || "goldfish".equals(hardware)
                || (product != null && (product.startsWith("sdk_") || product.startsWith("aosp_cf_")));
    }
}
