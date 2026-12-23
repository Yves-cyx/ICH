package com.yingjian.feiyi.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Screen and exported keepsake use the same physical layout. */
final class StampAlbum extends View {
    private final long[] dates;

    private final android.graphics.Bitmap seals;
    private final String signature;
    StampAlbum(Context context, long[] dates, android.graphics.Bitmap seals, String signature) {
        super(context);
        this.dates = dates;
        this.seals=seals;
        this.signature=signature;
        StringBuilder description = new StringBuilder("七印纪念册");
        for (Passport.Stamp stamp : Passport.Stamp.values()) {
            description.append("，").append(stamp.title).append(dates[stamp.ordinal()]>0 ? "已集" : "未集");
        }
        setContentDescription(description);
    }

    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(w, Math.round(w*1530f/1080));
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.save();
        canvas.scale(getWidth()/1080f,getWidth()/1080f);
        drawPage(canvas,dates,seals,signature);
        canvas.restore();
    }

    static void drawPage(Canvas c, long[] dates, android.graphics.Bitmap seals,String signature) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xfffaf1dc);
        c.drawRect(0,0,1080,1530,p);
        var random = new java.util.Random(182);
        p.setStrokeWidth(1.2f);
        for(int i=0;i<4400;i++) {
            float x=random.nextInt(1080), y=random.nextInt(1530);
            p.setColor(i%2==0 ? 0x1689693a : 0x5affffff);
            c.drawLine(x,y,x+random.nextInt(10),y+random.nextInt(6)-3,p);
        }
        p.setColor(0xffae8347);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        c.drawRect(22,22,1058,1508,p);
        c.drawRoundRect(37,37,1043,1493,45,45,p);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(35);
        c.drawText("遗  境  智  游     ·     非  遗  探  索  护  照",540,137,p);
        p.setTypeface(Typeface.create("serif",Typeface.BOLD));
        p.setColor(0xff1a4846);
        p.setTextSize(86);
        boolean complete = true;
        long finish=0;
        for (long time:dates) {
            if (time==0) complete=false;
            finish=Math.max(finish,time);
        }
        c.drawText(complete ? "七 印 合 璧" : "行 旅 印 记",540,260,p);
        var date = new SimpleDateFormat("yyyy.MM.dd",Locale.CHINA);
        for (var stamp:Passport.Stamp.values()) {
            int i=stamp.ordinal();
            int x=i<2 ? 370+i*340 : i<5 ? 220+(i-2)*320 : 370+(i-5)*340;
            int y=i<2 ? 467 : i<5 ? 801 : 1135;
            c.save();
            c.translate(x-116,y-116);
            c.scale(2.9f,2.9f);
            seal(c,p,stamp,dates[i]>0,i,seals);
            c.restore();
            p.setColor(0xff75644d);
            p.setTextSize(29);
            p.setTypeface(Typeface.DEFAULT);
            c.drawText(stamp.title,x,y+141,p);
            p.setTextSize(24);
            c.drawText(dates[i]>0 ? date.format(new Date(dates[i])) : "尚未到访",x,y+174,p);
        }
        p.setColor(0xff1a4846);
        if (!signature.isEmpty()) {
            p.setTextSize(41);
            p.setTypeface(Typeface.create("serif",Typeface.BOLD));
            c.drawText(signature+"  ·  珍藏",540,1376,p);
        }
        p.setTextSize(34);
        c.drawText(complete ? "集齐于   " + date.format(new Date(finish)) : "一程一印，记下手艺与相遇",540,1434,p);
    }

    static void seal(Canvas c,Paint p,Passport.Stamp stamp,boolean earned,int index,
                     android.graphics.Bitmap image) {
        int cell=stamp.ordinal(), col=cell%4,row=cell/4;
        int w=image.getWidth()/4,h=image.getHeight()/2;
        c.rotate(earned ? (index%2==0 ? -5 : 4) : 0,40,40);
        p.setFilterBitmap(true);
        p.setAlpha(earned ? 255 : 51);
        c.drawBitmap(image,new android.graphics.Rect(col*w,row*h,col*w+w,row*h+h),
                new android.graphics.RectF(1,1,79,79),p);
        p.setAlpha(255);
    }
}
