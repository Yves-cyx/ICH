package com.yingjian.feiyi.feature.waterfall;

import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import com.yingjian.feiyi.R;

import static com.yingjian.feiyi.feature.waterfall.CurtainStory.Act;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.Finger;
import static com.yingjian.feiyi.feature.waterfall.CurtainStory.unit;
import static com.yingjian.feiyi.feature.waterfall.PuppetRig.*;

@android.annotation.SuppressLint("ViewConstructor") // Added directly with a shared story.
final class WaterfallStage extends View {
    private final StageScene scene;
    private final CurtainStory story;
    private final WaterfallActivity.Performance performance;
    private final StageScore score;
    private final StageScore.Output sound;
    private final StageRecording take;
    private final Runnable update;
    private final Controls controls;
    private ShadowLesson lesson;
    private boolean settled;
    private float lessonStart;
    private final HandPanel handPanel = new HandPanel();
    private final HandMotion motion = new HandMotion();
    private final StageGuide guide = new StageGuide();
    private StageGuide.Tip tip = StageGuide.Tip.NONE;
    private int insetLeft, insetBottom;
    private Finger a,b;
    private boolean camera,touched,running;
    private boolean exporting;
    private long trackingExpiresAt, previousFrame;
    private final CurtainFlow flow;

    WaterfallStage(Context context,WaterfallActivity.Performance performance,Runnable update,
                   StageScore.Output sound) {
        super(context);
        this.sound=sound;
        this.performance=performance;
        take=performance.take;
        controls=performance.controls;
        flow=performance.flow;
        story=performance.story;
        score=new StageScore(sound);
        scene=new StageScene(context.getAssets());
        this.update=update;
        setClickable(true);
        setContentDescription(context.getString(R.string.waterfall_entry));
    }

    void reset() {
        take.clear();
        settled=false;
        lesson=null;
        touched=false;
        release();
        flow.advance(story,0);
        performance.time=0;
        previousFrame=0;
        controls.reset();
        score.reset();
    }

    boolean lessonAvailable() { return settled; }

    boolean isReplaying() { return take.playback()!=null; }

    boolean canReplay() {
        return settled && lesson==null && !isReplaying() && take.ready();
    }

    void startReplay() {
        if (!canReplay() || !take.play()) return;
        previousFrame=0;
        sound.restart();
        update.run();
        invalidate();
    }

    void exitReplay() {
        if (!isReplaying()) return;
        take.stop();
        previousFrame=0;
        sound.restart();
        update.run();
        invalidate();
    }

    // The curtain call is already complete. Leave its last frame on screen while
    // the worker renders the movie, without stopping the toolbar or the score.
    void exporting(boolean active) {
        if (exporting==active) return;
        exporting=active;
        previousFrame=0;
        invalidate();
    }

    void setRunning(boolean active) {
        running=active;
        previousFrame=0;
        if (active) invalidate();
        else release();
    }

    void restoreEnding() {
        if (story.act!=Act.FINALE) return;
        settled=true;
        flow.opening=1;
        if (performance.time==0) controls.restoreEnding(story);
    }

    void illustrate(ShadowLesson page) {
        lesson=page;
        lessonStart=performance.time;
        invalidate();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        previousFrame=0;
    }

    void setPanelInsets(int left, int bottom) {
        insetLeft=left;
        insetBottom=bottom;
    }

    void camera(boolean active) {
        camera=active;
        touched=false;
        release();
    }

    boolean touched() { return touched; }

    private void release() {
        guide.reset();
        tip=StageGuide.Tip.NONE;
        motion.clear();
        handPanel.clear();
        a=b=null;
        story.interrupt();
    }

    void observe(TrackedHand first,TrackedHand second,long time) {
        if (!camera || !running) return;
        boolean firstLeft=motion.sample(first==null ? null : first.finger,
                second==null ? null : second.finger,time);
        handPanel.setHands(firstLeft ? first : second,firstLeft ? second : first);
        a=motion.left.current;
        b=motion.right.current;
        trackingExpiresAt=SystemClock.uptimeMillis()+CurtainStory.MAX_SAMPLE_MS;
        story.acceptSides(a,b,time);
        // Several camera results can arrive before the next draw on a busy device.
        if (take.size()==0) take.capture(0,performance.time,story,controls,flow,0);
        tip=guide.sample(story,true,time);
        update.run();
    }

    int hint() {
        return switch(tip) {
            case FRAME -> R.string.waterfall_tip_frame;
            case STRAIGHTEN -> R.string.waterfall_tip_straight;
            case LEFT -> R.string.waterfall_tip_left;
            case RIGHT -> R.string.waterfall_tip_right;
            case UP -> R.string.waterfall_tip_up;
            case DOWN -> R.string.waterfall_tip_down;
            case TOUCH_LIGHT -> R.string.waterfall_tip_target;
            case SECOND -> camera ? R.string.waterfall_tip_second : R.string.waterfall_tip_second_touch;
            case LEVEL -> R.string.waterfall_tip_level;
            case CLOSER -> R.string.waterfall_tip_closer;
            case WIDER -> R.string.waterfall_tip_wider;
            case LOWER -> R.string.waterfall_tip_lower;
            case HIGHER -> camera ? R.string.waterfall_tip_higher : R.string.waterfall_tip_higher_touch;
            case NONE -> storyHint();
        };
    }

    private int storyHint() {
        if (camera && story.act!=Act.FINALE && a==null && b==null) return R.string.waterfall_missing;
        return switch(story.act) {
            case EXPLORE -> R.string.waterfall_explore;
            case PART -> story.joined ?
                    (camera?R.string.waterfall_split:R.string.waterfall_split_touch) :
                    (camera?R.string.waterfall_join:R.string.waterfall_join_touch);
            case BECKON -> story.lowered ?
                    (camera?R.string.waterfall_raise:R.string.waterfall_raise_touch) :
                    (camera?R.string.waterfall_lower:R.string.waterfall_lower_touch);
            case FINALE -> R.string.waterfall_finish;
        };
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!running || camera || story.act==Act.FINALE) return false;
        int type=event.getActionMasked();
        if (type==MotionEvent.ACTION_UP || type==MotionEvent.ACTION_CANCEL) {
            release();
            update.run();
            if (type==MotionEvent.ACTION_UP) performClick();
            return true;
        }
        touched=true;
        a=b=null;
        for(int i=0;i<event.getPointerCount();i++) {
            if (type==MotionEvent.ACTION_POINTER_UP && i==event.getActionIndex()) continue;
            Finger f=new Finger(unit(event.getX(i)/getWidth()),unit(event.getY(i)/getHeight()),true);
            if(a==null) a=f;
            else { b=f; break; }
        }
        update.run();
        return true;
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    @Override protected void onDraw(Canvas c) {
        long now=SystemClock.uptimeMillis();
        long elapsed=running && previousFrame!=0 ? Math.max(0,now-previousFrame) : 0;
        previousFrame=running ? now : 0;
        StageRecording.Playback replay=take.playback();
        boolean ended=false;
        if (replay!=null) {
            if (running) ended=replay.advance(elapsed,sound);
        } else if (running && !exporting) {
            advancePerformance(now,elapsed);
        }
        if (replay!=null) scene.replay(c,getWidth(),getHeight(),replay);
        else scene.draw(c,getWidth(),getHeight(),performance.time,story.act,controls,flow,
                story,lesson,performance.time-lessonStart,getResources().getDisplayMetrics().density);
        if (camera && replay==null && story.act!=Act.FINALE) {
            handPanel.draw(c,getWidth(),getHeight(),insetLeft,insetBottom,motion,story,now);
        }
        if (ended) {
            // Allow the last gong to ring out as the curtain call controls return.
            take.stop();
            previousFrame=0;
            post(update);
        }
        if(running && !exporting && isShown()) postInvalidateOnAnimation();
    }

    private void advancePerformance(long now,long elapsed) {
        if (!camera && a!=null && story.act!=Act.FINALE) {
            story.accept(a,b,now);
            tip=guide.sample(story,false,now);
            update.run();
        } else if(camera && (a!=null || b!=null) && now>trackingExpiresAt) {
            release();
            update.run();
        }
        // Limit physics steps but record the actual on-screen time between frames.
        float dt=Math.min(120,elapsed)*.001f;
        performance.time+=dt;
        float ease=1-(float)Math.exp(-dt/.076f);
        flow.advance(story,dt);
        controls.update(story,performance.time,ease);
        int hits=score.advance(story,controls,flow,performance.time);
        if (!settled) take.capture(elapsed,performance.time,story,controls,flow,hits);
        if (!settled && story.act==Act.FINALE && controls.actAge>=CurtainCall.LESSON_AT) {
            settled=true;
            post(update);
        }
    }
}
