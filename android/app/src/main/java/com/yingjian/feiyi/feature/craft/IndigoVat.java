package com.yingjian.feiyi.feature.craft;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import java.util.Random;

import static com.yingjian.feiyi.feature.craft.IndigoWaves.N;

/** The same surface normals drive the reflections, cloth refraction and contact highlights. */
final class IndigoVat {
    private final IndigoWaves waves = new IndigoWaves();
    private final Bitmap water = Bitmap.createBitmap(N,N,Bitmap.Config.ARGB_8888);
    private final int[] pixels = new int[N*N];
    private final float[] edge = new float[N*N];
    private final float[] ripples = new float[N], cross = new float[N];
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path mask = new Path();
    private final RectF vat = new RectF();
    private final Random noise = new Random(142);
    private final Drop[] drops = new Drop[68];
    private float lastTime, oldDepth, oldX, sprayWait, dripWait, nextWind;
    private int cursor;
    private float contactY, contactX, contactWidth, power;
    private static final class Drop {
        float x,y,dx,dy,ground,radius;
    }

    private final int[] sky=new int[N*N];
    private float[] mirrored;
    private int[] sheen;
    IndigoVat(android.content.res.Resources res) {
        android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();
        options.inSampleSize=4;
        Bitmap scene=android.graphics.BitmapFactory.decodeResource(res,
                com.yingjian.feiyi.R.drawable.craft_courtyard,options);
        Bitmap sample=Bitmap.createScaledBitmap(scene,N,N,true);
        sample.getPixels(sky,0,N,0,0,N,N);
        if(scene!=sample)scene.recycle();
        sample.recycle();
        for (int i=0;i<drops.length;i++) drops[i]=new Drop();
        for(int y=0;y<N;y++) for(int x=0;x<N;x++) {
            float u=(x+.5f)/N-.5f,v=(y+.5f)/N-.5f;
            edge[y*N+x]=unit((.25f-u*u-v*v)*27);
        }
    }

    private static float unit(float t) { return Math.max(0, Math.min(1,t)); }
    private float u(float x) { return (x-vat.left)/vat.width(); }
    private float v(float y) { return (y-vat.top)/vat.height(); }
    private float jitter() { return noise.nextFloat()*2-1; }

    boolean inside(float x, float y) {
        float dx=u(x)-.5f, dy=v(y)-.5f;
        return dx*dx+dy*dy < .235f;
    }

    void touch(float x, float y, boolean first) {
        if (!inside(x,y)) return;
        waves.disturb(u(x),v(y),first ? .035f : .024f,first ? -1.25f : -.22f);
        if (first) spray(u(x),v(y),.36f,7);
    }

    void advance(RectF bounds,float time,float x,float y,float width,float depth) {
        vat.set(bounds);
        float dt=Math.max(0,Math.min(.09f,time-lastTime));
        lastTime=time;
        contactX=u(x);
        contactY=v(y);
        contactWidth=width/vat.width();
        mask.rewind();
        mask.addOval(vat,Path.Direction.CW);
        if (time>=nextWind) {
            nextWind=time+.42f+noise.nextFloat()*.53f;
            waves.disturb(.78f+.08f*jitter(),.31f+.15f*jitter(),.045f,.18f+jitter()*.10f);
        }
        float delta=depth-oldDepth;
        float sideways=contactX-oldX;
        float speed=unit((Math.abs(delta)+Math.abs(sideways)*2)/Math.max(.01f,dt)*.32f);
        power=Math.max(speed,power*(float)Math.exp(-dt*4.8));
        sprayWait-=dt;
        dripWait-=dt;
        if (depth>.025f || oldDepth>.025f) {
            float impact=Math.min(1.1f,Math.max(-1.1f,delta*9));
            for(int i=-3;i<=3;i++) {
                float side=i/3f;
                waves.disturb(contactX+side*contactWidth*.46f,contactY+.009f*side*side,
                        .031f, -impact+side*sideways*10);
            }
            if (speed>.28f && sprayWait<=0 && depth>.045f) {
                for(int side=-1;side<=1;side+=2)
                    spray(contactX+side*contactWidth*.42f,contactY,speed,3+(int)(speed*7));
                sprayWait=.16f;
            }
        }
        oldDepth=depth;
        oldX=contactX;
        for (Drop drop:drops) {
            if(drop.radius<=0) continue;
            drop.x+=drop.dx*dt;
            drop.dy+=1.95f*dt;
            drop.y+=drop.dy*dt;
            if(drop.y>=drop.ground && drop.dy>0) {
                waves.disturb(drop.x,drop.ground,.019f,-Math.min(.65f,drop.radius*100));
                drop.radius=0;
            }
        }
        waves.advance(dt);
        shade(time);
    }

    private void spray(float x,float y,float strength,int count) {
        for(int i=0;i<count;i++) {
            Drop d=drops[cursor++ % drops.length];
            d.x=x+.018f*jitter();
            d.y=y;
            d.ground=y+.035f+noise.nextFloat()*.065f;
            d.dx=(.18f*jitter()+Math.signum(x-.5f)*.20f)*strength;
            d.dy=-(.23f+noise.nextFloat()*.64f)*strength;
            d.radius=.0017f+.0042f*noise.nextFloat()*strength;
        }
    }

    void drip(float x,float y) {
        if (dripWait>0 || v(y)>contactY-.025f) return;
        Drop d=drops[cursor++ % drops.length];
        d.x=u(x);
        d.y=v(y);
        d.ground=contactY+.06f*jitter();
        d.dx=.016f*jitter();
        d.dy=.03f;
        d.radius=.004f+.003f*noise.nextFloat();
        dripWait=.10f+noise.nextFloat()*.12f;
    }

    // A cool skylight on the right, a narrow warm reflection on the left and
    // moving highlights where the local surface normal faces the light.
    private void shade(float time) {
        for(int i=0;i<N;i++) {
            ripples[i]=(float)(.021*Math.sin(i*.51-time*3.5)+.013*Math.sin(i*.88+time*4.2));
            cross[i]=(float)(.017*Math.sin(i*.25+time*2.6)+.028*Math.cos(i*.13-time*1.8));
        }
        float[] h=waves.heights();
        for(int y=1;y<N-1;y++) {
            float b=(y+.5f)/N;
            for(int x=1;x<N-1;x++) {
                int k=y*N+x;
                if (edge[k]<=0) continue;
                float a=(x+.5f)/N;
                float dx=(h[k-1]-h[k+1])*.44f + ripples[y] + cross[(x+y/3)%N];
                float dy=(h[k-N]-h[k+N])*.54f + cross[y] + ripples[(y+x/4)%N];
                float sx=a+dx, sy=b+dy;
                float stripe=sx-.83f-.29f*(sy-.34f);
                float blue=1/(1+stripe*stripe*660+(sy-.36f)*(sy-.36f)*15);
                float gold=sx+.38f*sy-.35f;
                float sun=1/(1+gold*gold*1900+(sy-.27f)*(sy-.27f)*24);
                float glint=unit((dx-dy)*3.4f+blue*.84f+sun*.45f-.15f);
                glint*=glint;
                float light=unit(.35f+dy*2.3f+dx*1.3f+.26f*h[k]+.3f*(1-b));
                int r=(int)(4+light*8+blue*65+sun*106+glint*126);
                int g=(int)(14+light*37+blue*103+sun*79+glint*142);
                int bl=(int)(30+light*62+blue*128+sun*37+glint*134);
                // Distort the reflected sky with the very same gradients as the wet cloth.
                int skyX=(int)(unit(a+.45f*dx)*(N-1));
                int skyY=(int)(unit(.72f-.66f*b+.52f*dy)*(N-1));
                int env=sky[skyY*N+skyX];
                float mix=.26f-.12f*b;
                r+=(int)((env>>16&255)*mix*.72f);
                g+=(int)((env>>8&255)*mix);
                bl+=(int)((env&255)*mix*1.17f);
                pixels[k]=((int)(edge[k]*244)<<24) | Math.min(255,r)<<16 |
                        Math.min(255,g)<<8 | Math.min(255,bl);
            }
        }
        water.setPixels(pixels,0,N,0,0,N,N);
    }

    float surfaceAt(float x) {
        float level=waves.height(u(x),contactY);
        return vat.top+vat.height()*(contactY+.012f*Math.max(-2,Math.min(2,level)));
    }

    float refraction(float x,float y) {
        return vat.width()*.012f*Math.max(-1,Math.min(1,waves.height(u(x),v(y))));
    }

    void background(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        p.setAlpha(255);
        c.drawBitmap(water,null,vat,p);
    }

    // Mirror the lower hem into the basin. Sampling the wave heights keeps the
    // displacement, glints and silhouette in phase as the bundle is lifted.
    void reflection(Canvas c,Bitmap cloth,float[] vertices,int n,float opacity){
        if(opacity<=0 || vat.isEmpty())return;
        if(mirrored==null || mirrored.length!=vertices.length){
            mirrored=new float[vertices.length];
            sheen=new int[vertices.length/2];
        }
        for(int row=0,i=0;row<=n;row++){
            float v=row/(float)n;
            int a=(int)(opacity*109*v*v);
            for(int col=0;col<=n;col++,i++){
                int hem=n*(n+1)+col;
                float bottom=vertices[hem*2+1];
                float y=bottom+(bottom-vertices[i*2+1])*.56f;
                float x=vertices[i*2];
                float shift=refraction(x,y);
                mirrored[2*i]=x+shift*1.62f+vat.width()*.006f*ripples[row%N]*23;
                mirrored[2*i+1]=y+shift*.83f;
                sheen[i]=(a<<24)|0x639ac6;
            }
        }
        c.save();c.clipPath(mask);p.setAlpha(255);
        c.drawBitmapMesh(cloth,n,n,mirrored,0,sheen,0,p);
        c.restore();
    }

    void submerge(Canvas c,Path cloth,float depth,float time) {
        if(depth<=0) return;
        float x=vat.left+vat.width()*contactX;
        float w=vat.width()*contactWidth;
        float y=vat.top+vat.height()*contactY;
        float contact=unit(depth*12);
        c.save();
        c.clipPath(mask);
        c.clipPath(cloth);
        line.rewind();
        for(int i=0;i<=64;i++) {
            float px=x+w*(i/48f-.67f);
            float py=surfaceAt(px)+vat.height()*(float)(.005*Math.sin(time*6+i*.49)+.003*Math.cos(i*.96-time*4));
            if (i==0) line.moveTo(px,py); else line.lineTo(px,py);
        }
        line.lineTo(x+w,y+vat.height());
        line.lineTo(x-w,y+vat.height());
        line.close();
        c.save();
        c.clipPath(line);
        p.setStyle(Paint.Style.FILL);
        p.setAlpha((int)(contact*(137+depth*42)));
        c.drawBitmap(water,null,vat,p);
        c.restore();
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(0x772578ad);
        p.setStrokeWidth(w*.045f);
        c.drawPath(line,p);
        p.setColor(0xc6d2faff);
        p.setStrokeWidth(w*.009f);
        c.drawPath(line,p);
        c.restore();

        c.save();
        c.clipPath(mask);
        for(int i=0;i<44;i++) {
            float f=(time*(.66f+i%4*.24f)+i*.618f)%1;
            float side=(i%2==0 ? -1 : 1);
            float px=x+side*w*(.32f+.23f*f+.06f*(float)Math.sin(i*33));
            float py=surfaceAt(px)+w*(float)(.13*f*Math.sin(i*2.7));
            float r=vat.width()*(.0016f+.0013f*(i%5))*(1-.45f*f);
            p.setColor(0xffc1effc);
            p.setAlpha((int)(contact*(68+165*power)*(1-f)));
            p.setStrokeWidth(vat.width()*.0019f);
            c.drawCircle(px,py,r,p);
        }
        c.restore();
    }
    private final Path line=new Path();

    void sprayLayer(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        for(Drop d:drops) {
            if (d.radius<=0) continue;
            float x=vat.left+d.x*vat.width(), y=vat.top+d.y*vat.height(), r=d.radius*vat.width();
            float stretch=1+Math.abs(d.dy)*1.8f;
            p.setColor(0xbb4d9bcd);
            c.drawOval(x-r,y-stretch*r,x+r,y+stretch*r,p);
            p.setColor(0xffdcfcff);
            c.drawCircle(x-.25f*r,y-.5f*r,r*.56f,p);
        }
    }
}
