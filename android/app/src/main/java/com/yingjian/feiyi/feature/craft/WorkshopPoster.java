package com.yingjian.feiyi.feature.craft;

import android.graphics.*;
import android.net.Uri;
import android.view.View;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.yingjian.feiyi.R;

/** Scene export is separate from the unframed work used by the personal gallery. */
final class WorkshopPoster {
    private final ActivityResultLauncher<String> launcher;
    private final AppCompatActivity owner;
    private final CraftWorks.Kind kind;
    private final int scene;

    WorkshopPoster(AppCompatActivity owner,CraftWorks.Kind kind,int scene) {
        this.owner=owner;
        this.kind=kind;
        this.scene=scene;
        launcher=owner.registerForActivityResult(new ActivityResultContracts.CreateDocument("image/png"),this::save);
    }

    void choose() {launcher.launch("遗境智游-"+owner.getString(kind.title)+"-场景海报.png");}

    private void save(Uri uri) {
        if(uri==null)return;
        View view=owner.findViewById(scene);
        view.post(()->{
            if(owner.isDestroyed() || owner.isFinishing() || view.getWidth()<1 || view.getHeight()<1)return;
            Bitmap page=render(view,owner.getString(kind.title));
            new Thread(()->{
                boolean ok;
                try {ok=CraftWorks.write(owner,kind,uri,page);}
                finally {page.recycle();}
                owner.runOnUiThread(()->{
                    if(!owner.isDestroyed())Toast.makeText(owner,ok?"场景海报已导出":"导出失败，请重试",Toast.LENGTH_SHORT).show();
                });
            },"poster-png").start();
        });
    }

    static Bitmap render(View scene,String title) {
        float scale=1080f/scene.getWidth();
        int h=Math.round(scene.getHeight()*scale);
        Bitmap bitmap=Bitmap.createBitmap(1080,h+178,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);
        canvas.drawColor(0xff1e1512);
        canvas.save();
        canvas.clipRect(0,0,1080,h);
        canvas.scale(scale,scale);
        scene.draw(canvas);
        canvas.restore();
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xffd6b077);
        canvas.drawRect(0,h,1080,h+4,p);
        p.setTypeface(Typeface.SERIF);
        p.setTextSize(62);
        p.setColor(0xffffedcb);
        canvas.drawText(title,60,h+110,p);
        p.setTextAlign(Paint.Align.RIGHT);
        p.setTextSize(32);
        p.setColor(0xffdfbf94);
        canvas.drawText("遗境智游  ·  手作工坊",1018,h+101,p);
        return bitmap;
    }
}
