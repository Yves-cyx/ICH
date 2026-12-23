package com.yingjian.feiyi.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import androidx.core.content.ContextCompat;
import com.yingjian.feiyi.R;

/** Independent drawables share one texture. The last cell provides the default pine avatar. */
final class StampSheet extends Drawable {
    private final Bitmap art;
    private final Rect cell;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    static StampSheet seal(Context context, Passport.Stamp kind) {
        return new StampSheet(context, switch (kind) {
            case READ -> 0;
            case PAPER -> 1;
            case GALLERY -> 2;
            case DYE -> 4;
            case TYPE -> 5;
            case QUIZ -> 6;
            case STAGE -> 7;
        });
    }

    static StampSheet avatar(Context context) { return new StampSheet(context, 8); }

    private StampSheet(Context context, int index) {
        art = ((BitmapDrawable) ContextCompat.getDrawable(context, R.drawable.ich_stamps)).getBitmap();
        int size = art.getWidth() / 3;
        if (index == 8) {
            cell = new Rect(843, 844, 1214, 1215);
        } else {
            if ((context.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES)
                ink.setColorFilter(new android.graphics.PorterDuffColorFilter(0xffef8060, android.graphics.PorterDuff.Mode.SRC_IN));
            int x = index % 3 * size, y = index / 3 * size;
            cell = new Rect(x + 6, y + 6, x + size - 6, y + size - 6);
        }
    }

    @Override public void draw(Canvas canvas) { canvas.drawBitmap(art, cell, getBounds(), ink); }
    @Override public int getIntrinsicWidth() { return cell.width(); }
    @Override public int getIntrinsicHeight() { return cell.height(); }
    @Override public void setAlpha(int alpha) { ink.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { ink.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
