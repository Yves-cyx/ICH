package com.yingjian.feiyi.feature.waterfall;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.lifecycle.MutableLiveData;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Retained with one performance. All UI state is owned by the main thread. */
final class StageExport {
    private static final String TAG="StageExport";
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    final MutableLiveData<Integer> progress=new MutableLiveData<>(-1);
    private Future<?> task;
    private Future<?> preparation;
    private volatile StageMix.Bank samples;
    private int generation;
    private boolean publishing;
    private File toShare;
    private boolean failed;
    private final Variant audible=new Variant(), silent=new Variant();

    private static final class Variant {
        File cached;
        boolean saved,shared;

        void clear() {
            if (!shared) discard(cached);
            cached=null;
            saved=shared=false;
        }
    }

    boolean busy() { return task!=null; }
    boolean publishing() { return publishing; }
    boolean saved(boolean sound) { return (sound ? audible : silent).saved; }

    // Decode only the packaged soundtrack during an audible replay. Both preparation
    // and export use the same serial worker, so they can never decode simultaneously.
    void prepareSound(Context app) {
        if (samples!=null || preparation!=null) return;
        preparation=worker.submit(()->{
            try {
                samples=StageMix.Bank.load(app);
            } catch (IOException | RuntimeException | OutOfMemoryError ignored) {
                // On cancellation or a decoder failure, retry only on explicit export.
            }
        });
    }

    void stopPreparing() {
        if (preparation!=null) preparation.cancel(true);
        preparation=null;
    }

    void start(Context app,StageRecording take,boolean sound,boolean save) {
        if (busy() || !take.offerMovie() || (save && saved(sound))) return;
        if (!sound) stopPreparing();
        Variant variant=sound ? audible : silent;
        int id=++generation;
        failed=false;
        toShare=null;
        if (variant.cached!=null && variant.cached.isFile()) {
            deliver(id,app,variant,save);
            return;
        }
        StageRecording.Playback movie=take.movie();
        task=worker.submit(()->{
            File target=null;
            try {
                if (sound && samples==null) samples=StageMix.Bank.load(app);
                target=StageMovies.create(app);
                new StageMovieWriter(app,movie,sound ? samples : null,target,percent->ui.post(()->{
                    if (id==generation) progress.setValue(percent);
                }));
                File ready=target;
                ui.post(()->{
                    if (id!=generation) {
                        discard(ready);
                        return;
                    }
                    variant.cached=ready;
                    task=null;
                    deliver(id,app,variant,save);
                });
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                discard(target);
                fail(id,e);
            }
        });
        progress.setValue(0);
    }

    private void deliver(int id,Context app,Variant variant,boolean save) {
        if (!save) {
            toShare=variant.cached;
            variant.shared=true;
            progress.setValue(-1);
            return;
        }
        // Once publication starts there is no second Save or Cancel racing the commit.
        publishing=true;
        File file=variant.cached;
        task=worker.submit(()->{
            try {
                StageMovies.save(app,file);
                ui.post(()->{
                    if (id!=generation) return;
                    variant.saved=true;
                    finish();
                });
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                fail(id,e);
            }
        });
        progress.setValue(100);
    }

    private void fail(int id,Throwable error) {
        ui.post(()->{
            if (id!=generation) return;
            Log.w(TAG,"Could not finish movie",error);
            failed=true;
            finish();
        });
    }

    private void finish() {
        task=null;
        publishing=false;
        progress.setValue(-1);
    }

    File consumeShare() {
        File file=toShare;
        toShare=null;
        return file;
    }

    boolean consumeFailure() {
        boolean result=failed;
        failed=false;
        return result;
    }

    void cancel() {
        if (publishing) return;
        stopPreparing();
        generation++;
        if (task!=null) task.cancel(true);
        finish();
    }

    void reset() {
        stopPreparing();
        generation++;
        if (task!=null) task.cancel(true);
        audible.clear();
        silent.clear();
        failed=false;
        toShare=null;
        finish();
    }

    void close() {
        reset();
        worker.shutdownNow();
    }

    private static void discard(File file) {
        if (file!=null && file.exists() && !file.delete()) Log.w(TAG,"Could not remove cached movie");
    }
}
