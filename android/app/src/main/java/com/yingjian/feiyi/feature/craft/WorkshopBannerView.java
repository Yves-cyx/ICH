package com.yingjian.feiyi.feature.craft;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;
import com.yingjian.feiyi.R;

public final class WorkshopBannerView extends View {
    private final WorkshopAtmosphere atmosphere;

    public WorkshopBannerView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        atmosphere = new WorkshopAtmosphere(context, R.drawable.craft_workshop_background,
                WorkshopAtmosphere.Scene.PAPER);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        atmosphere.draw(canvas, this, .44f);
    }
}
