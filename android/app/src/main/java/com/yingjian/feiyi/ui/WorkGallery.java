package com.yingjian.feiyi.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yingjian.feiyi.feature.craft.CraftWorks;
import java.io.IOException;

/** A non-destructive mount. Only the optional mounted copy includes the local name. */
final class WorkGallery extends View {
    private final String kind;
    private final Bitmap original;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final ScaleGestureDetector pinch;
    private final GestureDetector drag;
    private float scale=1,x,y;
    private boolean mounted=true;
    private String name;

    static String name(Context ctx,CraftWorks.SavedWork work) {
        return ctx.getSharedPreferences("work_titles",0).getString(work.file().getName(),work.title());
    }

    static boolean export(Context app,String file,android.net.Uri uri) {
        for(var work:CraftWorks.listSaved(app)) {
            if(!work.file().getName().equals(file)) continue;
            var meta=CraftWorks.parseMetadata(work.file());
            Bitmap image=CraftWorks.decodeImage(work.file(),1800);
            if(image==null) return false;
            Bitmap copy=Bitmap.createBitmap(1440,1920,Bitmap.Config.ARGB_8888);
            try (var out=app.getContentResolver().openOutputStream(uri,"w")) {
                var canvas=new Canvas(copy);
                canvas.scale(1.6f,1.6f);
                drawMount(canvas,image,meta==null ? "" : meta.kind(),name(app,work),
                        new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG));
                return out!=null && copy.compress(Bitmap.CompressFormat.PNG,100,out);
            } catch(IOException|RuntimeException error) { return false; }
            finally { image.recycle(); copy.recycle(); }
        }
        return false;
    }

    private static void drawMount(Canvas c,Bitmap image,String kind,String title,Paint p) {
        boolean dye="tie_dye".equals(kind), paper="paper_cut".equals(kind);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0,0,750,1200,dye?0xff455968:paper?0xff672e24:0xff364e44,
                dye?0xff131f2c:paper?0xff2c1511:0xff131e1c,Shader.TileMode.CLAMP));
        c.drawRect(0,0,900,1200,p);
        p.setShader(null);
        p.setColor(0x30efd7ae);
        for(int i=0;i<900;i+=7) c.drawLine(i,0,i,1200,p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);
        p.setColor(0xa6f3d197);
        c.drawRect(23,23,877,1177,p);
        if(paper) {
            for(int i=0;i<4;i++) {
                c.save();
                c.translate(i%2==0?23:877,i<2?23:1177);
                c.scale(i%2==0?1:-1,i<2?1:-1);
                c.drawRect(12,12,42,42,p);
                c.drawLine(0,27,160,27,p);
                c.drawLine(27,0,27,160,p);
                c.restore();
            }
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x5e080503);
        c.drawRect(83,106,843,1046,p);
        p.setColor(dye?0xffdae1dc:0xfff6ecd4);
        c.drawRect(70,85,830,1025,p);
        if(!paper) {
            p.setShader(new LinearGradient(0,70,0,105,0xffb88753,0xff331e11,Shader.TileMode.CLAMP));
            c.drawRoundRect(41,70,859,105,11,11,p);
            if(!dye) {
                c.save(); c.translate(0,931); c.drawRoundRect(41,70,859,105,11,11,p); c.restore();
            }
            p.setShader(null);
            if(dye) {
                p.setColor(0xffad9162);
                for(int i:new int[]{147,724}) c.drawRoundRect(i,59,i+29,129,5,5,p);
                p.setColor(0xffe3e6df);
                p.setStrokeWidth(3);
                for(int i=73;i<830;i+=6) c.drawLine(i,1025,i-3,1043+i%13,p);
            }
        }
        float ratio=Math.min(716f/image.getWidth(),868f/image.getHeight());
        float w=image.getWidth()*ratio*.5f,h=image.getHeight()*ratio*.5f;
        c.drawBitmap(image,null,new RectF(450-w,555-h,450+w,555+h),p);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create("serif",Typeface.NORMAL));
        p.setColor(0xffffe5ba);
        p.setTextSize(45);
        p.setTextScaleX(Math.min(1,730f/Math.max(1,p.measureText(title))));
        c.drawText(title,450,1133,p);
        p.setTextScaleX(1);
    }

    WorkGallery(Context context,Bitmap original,String title,String kind) {
        super(context);
        this.kind=kind;
        this.original=original;
        this.name=title;
        setContentDescription(title+"，双击放大或还原，双指缩放");
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d) {
                zoom(scale*d.getScaleFactor(),d.getFocusX(),d.getFocusY());
                return true;
            }
        });
        drag=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onDoubleTap(MotionEvent e) {
                zoom(scale>1 ? 1 : 2.5f,e.getX(),e.getY()); return true;
            }
            @Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy) {
                if(b.getPointerCount()==1) { x-=dx; y-=dy; clamp(); }
                return true;
            }
        });
    }
    private void zoom(float value,float fx,float fy) {
        float next=Math.max(1,Math.min(value,5));
        x=fx-(fx-x)*next/scale; y=fy-(fy-y)*next/scale;
        scale=next; clamp();
    }
    private void clamp() {
        x=Math.max((1-scale)*getWidth(),Math.min(x,0));
        y=Math.max((1-scale)*getHeight(),Math.min(y,0));
        invalidate();
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        pinch.onTouchEvent(event); drag.onTouchEvent(event); return true;
    }
    @Override protected void onDraw(Canvas c) {
        c.save();
        c.translate(x,y);
        c.scale(scale,scale);
        float w=mounted?900:original.getWidth(),h=mounted?1200:original.getHeight();
        float fit=Math.min(getWidth()/w,getHeight()/h);
        c.translate((getWidth()-w*fit)/2,(getHeight()-h*fit)/2);
        c.scale(fit,fit);
        if(mounted) drawMount(c,original,kind,name,brush);
        else {
            c.drawColor(0xfffaf7ee);
            c.drawBitmap(original,null,new RectF(0,0,w,h),brush);
        }
        c.restore();
    }
    private TextView button(LinearLayout row,String label,Runnable click) {
        TextView text=new TextView(getContext());
        text.setText(label); text.setTextColor(0xfff4e8cf);
        text.setGravity(Gravity.CENTER); text.setTextSize(15);
        text.setOnClickListener(v -> click.run());
        row.addView(text,new LinearLayout.LayoutParams(0,-1,1));
        return text;
    }
    void present(String detail,CraftWorks.SavedWork work,Runnable onRename,
                 Runnable export,Runnable frame,Runnable upload) {
        var ctx=getContext();
        var dialog=new Dialog(ctx,android.R.style.Theme_Material_NoActionBar);
        var root=new LinearLayout(ctx);
        root.setBackgroundColor(0xff151715); root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        int h=Math.round(54*getResources().getDisplayMetrics().density);
        var row=new LinearLayout(ctx); root.addView(row,-1,h);
        button(row,"返回",dialog::dismiss);
        var mode=button(row,"看原图",()->{});
        mode.setOnClickListener(v -> {
            mounted=!mounted; zoom(1,0,0); mode.setText(mounted?"看原图":"看装裱");
        });
        if(work!=null) button(row,"改名",()->{
            var input=new EditText(ctx);
            input.setSingleLine(); input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
            input.setText(name); input.selectAll();
            new MaterialAlertDialogBuilder(ctx).setTitle("本机作品名称").setView(input)
                    .setPositiveButton("保存",(d,i) -> {
                        String newName=input.getText().toString().trim();
                        if(newName.isEmpty()) return;
                        ctx.getSharedPreferences("work_titles",0).edit().putString(work.file().getName(),newName).apply();
                        name=newName; setContentDescription(name); invalidate(); onRename.run();
                    }).setNegativeButton("取消",null).show();
        });
        root.addView(this,new LinearLayout.LayoutParams(-1,0,1));
        var note=new TextView(ctx);
        note.setText(detail+"\n双指缩放  ·  双击还原或放大");
        note.setGravity(Gravity.CENTER); note.setTextSize(13); note.setTextColor(0xffc9c3b0);
        root.addView(note,-1,h);
        if(work!=null) {
            var bottom=new LinearLayout(ctx); root.addView(bottom,-1,h);
            button(bottom,"导出原图",export);
            button(bottom,"导出装裱",frame);
            if(upload!=null) button(bottom,"上传原图",()->{ dialog.dismiss(); upload.run(); });
        }
        dialog.setContentView(root);
        dialog.show();
    }
}