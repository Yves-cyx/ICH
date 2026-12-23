package com.yingjian.feiyi.feature.craft;

import android.graphics.*;
import java.util.ArrayList;

/** All coordinates stay in the original paper space. Reversing a fold intersects
 * both halves with their actual pre-fold footprint, including partial overlaps. */
final class FoldStack {
    static final int LIMIT = 5;
    final ArrayList<Step> steps = new ArrayList<>();
    final ArrayList<float[]> cuts = new ArrayList<>();
    final Path[] stages = new Path[LIMIT + 1];
    final Path[] blanks = new Path[LIMIT + 1];
    final RectF[] bounds = new RectF[LIMIT + 1];
    final Path creases = new Path();
    private final Path scrap = new Path();
    private final RectF scrapBox = new RectF();
    private float dropTime = -10;

    static final class Step {
        final int kind;
        final Matrix mirror = new Matrix();
        final float angle, pivot;
        final Path fixed = new Path(), moving = new Path();
        final Path half = new Path();

        Step(int kind, Path source) {
            this.kind=kind;
            // Use the midpoint along the normal, including for a triangle folded diagonally again.
            angle = switch(kind){
                case 0 -> 90;
                case 1 -> 0;
                case 2 -> 45;
                case 3 -> -90;
                case 4 -> 180;
                case 5 -> -135;
                case 6 -> -45;
                case 7 -> 135;
                default -> throw new IllegalArgumentException("fold direction");
            };
            Matrix rotation = new Matrix();
            rotation.setRotate(-angle);
            Path local = new Path();
            source.transform(rotation,local);
            RectF b = new RectF();
            local.computeBounds(b,true);
            pivot = b.centerX();
            half.addRect(-4,-4,pivot,4,Path.Direction.CW);
            rotation.setRotate(angle);
            half.transform(rotation);
            mirror.setRotate(-angle);
            mirror.postScale(-1,1,pivot,0);
            mirror.postRotate(angle);
        }

        Path fold(Path source) {
            Path a=new Path(), b=new Path();
            a.op(source,half,Path.Op.INTERSECT);
            b.op(source,half,Path.Op.DIFFERENCE);
            b.transform(mirror);
            a.op(b,Path.Op.UNION);
            return a;
        }

        void split(Path source) {
            fixed.op(source,half,Path.Op.INTERSECT);
            moving.op(source,half,Path.Op.DIFFERENCE);
        }
    }

    FoldStack() {
        blanks[0] = new Path();
        blanks[0].addRect(-1,-1,1,1,Path.Direction.CW);
        bounds[0]=new RectF(-1,-1,1,1);
        rebuild();
    }

    int count() { return steps.size(); }
    int[] directions() {
        int[] result=new int[count()];
        for(int i=0;i<result.length;i++) result[i]=steps.get(i).kind;
        return result;
    }

    void fold(int kind) {
        if(count()>=LIMIT || !cuts.isEmpty()) return;
        int i=count();
        Step step=new Step(kind,blanks[i]);
        blanks[i+1]=step.fold(blanks[i]);
        bounds[i+1]=new RectF();
        blanks[i+1].computeBounds(bounds[i+1],true);
        steps.add(step);
        updateCreases();
        rebuild();
    }

    void undo() {
        if(!cuts.isEmpty()) cuts.remove(cuts.size()-1);
        else if(count()>0) {
            steps.remove(count()-1);
            updateCreases();
        }
        dropTime=-10;
        rebuild();
    }

    void restore(int[] directions,ArrayList<float[]> data) {
        if(directions!=null) for(int d:directions) fold(d);
        cuts.addAll(data);
        rebuild();
    }

    // A crease only crosses the stack that existed at that step. Reflect its
    // strip through every earlier fold to find all lines on the open sheet.
    private void updateCreases() {
        creases.rewind();
        for (int i=0; i<count(); ++i) {
            Step step=steps.get(i);
            Path strip=new Path();
            strip.addRect(step.pivot-.003f,-3,step.pivot+.003f,3,Path.Direction.CW);
            Matrix rotation=new Matrix();
            rotation.setRotate(step.angle);
            strip.transform(rotation);
            strip.op(blanks[i],Path.Op.INTERSECT);
            for (int j=i-1; j>=0; --j) {
                Path other=new Path();
                strip.transform(steps.get(j).mirror,other);
                strip.op(other,Path.Op.UNION);
                strip.op(blanks[j],Path.Op.INTERSECT);
            }
            creases.op(strip,Path.Op.UNION);
        }
    }

    private void rebuild() {
        Path p=new Path(blanks[count()]);
        for(float[] cut:cuts) p.op(path(cut),Path.Op.DIFFERENCE);
        unfold(p);
    }

    private void unfold(Path p) {
        stages[count()]=p;
        for(int i=count()-1;i>=0;i--) {
            Step step=steps.get(i);
            Path back=new Path();
            stages[i+1].transform(step.mirror,back);
            back.op(stages[i+1],Path.Op.UNION);
            back.op(blanks[i],Path.Op.INTERSECT);
            stages[i]=back;
            step.split(back);
        }
    }

    private static Path path(float[] points) {
        Path p=new Path();
        p.moveTo(points[0],points[1]);
        for(int i=2;i<points.length;i+=2) p.lineTo(points[i],points[i+1]);
        p.close();
        return p;
    }

    // Join an edge-to-edge stroke along the shorter arc, even on a diagonal edge.
    private float[] close(float[] stroke,int size,float tolerance) {
        if(size<6) return null;
        if(Math.hypot(stroke[0]-stroke[size-2],stroke[1]-stroke[size-1])<=tolerance)
            return java.util.Arrays.copyOf(stroke,size);
        PathMeasure m=new PathMeasure(blanks[count()],true);
        float length=m.getLength();
        if(length<=0) return null;
        int n=512;
        float[] xy=new float[2];
        float a=tolerance,b=tolerance;
        int start=-1,end=-1;
        for(int i=0;i<n;i++){
            m.getPosTan(length*i/n,xy,null);
            float d=(float)Math.hypot(xy[0]-stroke[0],xy[1]-stroke[1]);
            if(d<a){a=d;start=i;}
            d=(float)Math.hypot(xy[0]-stroke[size-2],xy[1]-stroke[size-1]);
            if(d<b){b=d;end=i;}
        }
        if(start<0 || end<0) return null;
        int delta=(start-end+n+n/2)%n-n/2;
        float[] out=java.util.Arrays.copyOf(stroke,size+(Math.abs(delta)+1)*2);
        for(int j=0;j<=Math.abs(delta);j++) {
            int i=(end+Integer.signum(delta)*j+n)%n;
            m.getPosTan(length*i/n,xy,null);
            out[size++]=xy[0];out[size++]=xy[1];
        }
        return out;
    }

    boolean cut(float[] points,int size,float tolerance,float now) {
        if(cuts.size()>=PaperCutDocument.MAX_CUTS) return false;
        float[] c=close(points,size,tolerance);
        if(c==null) return false;
        Path remaining = new Path(stages[count()]);
        if(!scrap.op(remaining,path(c),Path.Op.INTERSECT) || scrap.isEmpty()) return false;
        scrap.computeBounds(scrapBox,true);
        if(Math.min(scrapBox.width(),scrapBox.height())<.003f) return false;
        if(!remaining.op(scrap,Path.Op.DIFFERENCE) || remaining.isEmpty()) return false;
        cuts.add(c);
        unfold(remaining);
        dropTime=now;
        return true;
    }

    float scale(float level,float side) {
        int i=(int)level;
        float a=fit(bounds[i],side);
        return i==count()?a:a+(fit(bounds[i+1],side)-a)*(level-i);
    }

    private static float fit(RectF b,float side) {return side/Math.max(b.width(),b.height());}

    void draw(Canvas c,PaperCutRenderer renderer,float level,float now,float side,Paint paint) {
        int i=(int)level;
        float f=level-i;
        RectF a=bounds[i],b=bounds[Math.min(i+1,count())];
        c.scale(scale(level,side),scale(level,side));
        c.translate(-a.centerX()*(1-f)-b.centerX()*f,-a.centerY()*(1-f)-b.centerY()*f);
        if(f==0) {
            renderer.layer(c,stages[i],0);
            if(i==count() && now>=dropTime && now-dropTime<1)
                renderer.scrap(c,scrap,scrapBox.centerX(),scrapBox.centerY(),now-dropTime);
        } else {
            Step step=steps.get(i);
            float lift=(float)Math.sin(Math.PI*f);
            renderer.layer(c,step.fixed,0);
            float cosine=(float)Math.cos(Math.PI*f);
            // Project the moving flap onto the stationary half, following the hinge.
            c.save();
            c.clipPath(step.fixed);
            c.rotate(step.angle);
            paint.setStyle(Paint.Style.FILL);
            for(int shadow=0;shadow<3;shadow++) {
                c.save();
                c.scale(-(.15f+.13f*shadow)*lift,1,step.pivot,0);
                c.rotate(-step.angle);
                paint.setColor(((int)(lift*41)<<24)|0x380900);
                c.drawPath(step.moving,paint);
                c.restore();
            }
            c.restore();
            if(Math.abs(cosine)>.002f) {
                c.save();
                c.rotate(step.angle);
                c.scale(cosine,1f,step.pivot,0);
                c.skew(0,.08f*lift);
                c.translate(0,-.08f*lift*step.pivot);
                c.rotate(-step.angle);
                renderer.layer(c,step.moving,(int)(lift*89));
                c.clipPath(step.moving);
                c.rotate(step.angle);
                float thickness=.125f/Math.max(.24f,Math.abs(cosine));
                paint.setColor(0xffffdfa2);
                for(int band=0;band<16;band++) {
                    paint.setAlpha((int)(lift*126*(1-band/16f)));
                    c.drawRect(step.pivot+thickness*band/16,-3,step.pivot+thickness*(band+1)/16,3,paint);
                }
                paint.setAlpha(255);
                c.restore();
            }
        }
        if(i==0 && f==0 && count()>0) renderer.foldMarks(c, stages[0], creases);
    }

}
