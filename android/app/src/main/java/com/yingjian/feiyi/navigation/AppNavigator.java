package com.yingjian.feiyi.navigation;

import android.app.Activity;
import android.content.Intent;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.feature.craft.CraftWorkshopActivity;
import com.yingjian.feiyi.feature.craft.PaperIntroActivity;
import com.yingjian.feiyi.feature.craft.TieDyeActivity;
import com.yingjian.feiyi.feature.craft.WoodTypeActivity;
import com.yingjian.feiyi.feature.viewer.ViewerActivity;
import com.yingjian.feiyi.feature.waterfall.WaterfallActivity;

public final class AppNavigator {
    private AppNavigator() {}

    public static void openWaterfall(Activity from) {
        from.startActivity(new Intent(from, WaterfallActivity.class));
    }

    public static void openCraftWorkshop(Activity from) {
        from.startActivity(new Intent(from, CraftWorkshopActivity.class));
    }

    public static void openPaper(Activity from) {
        from.startActivity(new Intent(from, PaperIntroActivity.class));
    }

    public static void openDye(Activity from) {
        from.startActivity(new Intent(from, TieDyeActivity.class));
    }

    public static void openType(Activity from) {
        from.startActivity(new Intent(from, WoodTypeActivity.class));
    }

    public static void openViewer(Activity from, String assetId) {
        if (!ViewerActivity.isSupported(from)) {
            new MaterialAlertDialogBuilder(from)
                    .setTitle(R.string.gallery)
                    .setMessage(R.string.viewer_unsupported)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }
        from.startActivity(new Intent(from, ViewerActivity.class)
                .putExtra(ViewerActivity.EXTRA_ASSET_ID, assetId));
    }
}
