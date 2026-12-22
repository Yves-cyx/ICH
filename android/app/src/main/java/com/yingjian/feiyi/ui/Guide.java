package com.yingjian.feiyi.ui;

import android.app.Activity;
import android.content.Intent;
import androidx.appcompat.widget.Toolbar;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.feature.craft.PaperIntroActivity;
import com.yingjian.feiyi.feature.craft.TieDyeActivity;
import com.yingjian.feiyi.feature.craft.WoodTypeActivity;
import com.yingjian.feiyi.feature.viewer.Exhibit;
import com.yingjian.feiyi.navigation.AppNavigator;

public final class Guide {
    private Guide() {}
    static Intent intent(Activity from, String title) {
        return Passport.next(from, AssistantActivity.class).putExtra("guideTopic", title)
                .putExtra("returnCatalog", from instanceof MainActivity)
                .putExtra("fromActivity", from.getClass().getName());
    }

    public static void open(Activity from, String topic) {
        from.startActivity(intent(from, topic));
    }

    public static void attach(Activity from, Toolbar bar, String title) {
        // The separate craft-only APK does not register the chat activity.
        if (Passport.owner(from) == null) return;
        bar.getMenu().add(R.string.guide_ask).setOnMenuItemClickListener(item -> {
            open(from, title);
            return true;
        }).setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_IF_ROOM);
    }

    static void visit(Activity activity, String destination) {
        switch (destination) {
            case "折纸剪花" -> activity.startActivity(Passport.next(activity, PaperIntroActivity.class));
            case "扎染开布" -> activity.startActivity(Passport.next(activity, TieDyeActivity.class));
            case "木活字印刷" -> activity.startActivity(Passport.next(activity, WoodTypeActivity.class));
            case "水帘洞戏台" -> AppNavigator.openWaterfall(activity);
            default -> {
                for (Exhibit item : Exhibit.values()) {
                    if (item.label.equals(destination)) {
                        AppNavigator.openViewer(activity, item.assetId);
                        return;
                    }
                }
            }
        }
    }
}
