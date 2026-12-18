package com.yingjian.feiyi.feature.waterfall;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.os.SystemClock;

import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker;

import java.nio.ByteBuffer;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Front camera only. Every frame is consumed on one worker and discarded without a preview. */
final class HandCamera {
    interface Output {
        void hands(TrackedHand a, TrackedHand b, long time);
        void failed();
    }

    private final FragmentActivity owner;
    private final Output output;
    private final Executor ui;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Matrix rotation = new Matrix();
    private ProcessCameraProvider provider;
    private ImageAnalysis analysis;
    private HandLandmarker tracker;
    private Bitmap buffer;
    private volatile boolean closed;
    private long last = -1;

    HandCamera(FragmentActivity owner, Output output) {
        this.owner = owner;
        this.output = output;
        ui = ContextCompat.getMainExecutor(owner);
    }

    void start() {
        // Let CameraX enumerate cameras while MediaPipe loads on the worker.
        worker.execute(() -> {
            try {
                var future = ProcessCameraProvider.getInstance(owner);
                var options = HandLandmarker.HandLandmarkerOptions.builder()
                        .setBaseOptions(BaseOptions.builder()
                                .setModelAssetPath("waterfall/hand_landmarker.task").build())
                        .setRunningMode(RunningMode.VIDEO)
                        .setNumHands(2)
                        .setMinHandDetectionConfidence(.55f)
                        .setMinHandPresenceConfidence(.52f)
                        .setMinTrackingConfidence(.5f).build();
                tracker = HandLandmarker.createFromOptions(owner.getApplicationContext(), options);
                future.addListener(() -> {
                    if (closed) return;
                    try {
                        provider = future.get();
                        bind();
                    } catch (Exception e) {
                        fail();
                    }
                }, ui);
            } catch (RuntimeException | LinkageError e) {
                fail();
            }
        });
    }

    private void bind() {
        analysis = new ImageAnalysis.Builder()
                .setTargetRotation(owner.getWindowManager().getDefaultDisplay().getRotation())
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
        analysis.setAnalyzer(worker, this::analyze);
        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis);
    }

    private void analyze(ImageProxy image) {
        Bitmap rotated = null;
        try {
            if (closed) return;
            long time = SystemClock.uptimeMillis();
            if (time - last < 32) return;
            last = time;
            int w = image.getWidth(), h = image.getHeight();
            ImageProxy.PlaneProxy plane = image.getPlanes()[0];
            int paddedWidth = plane.getRowStride() / plane.getPixelStride();
            if (buffer == null || buffer.getWidth() != paddedWidth || buffer.getHeight() != h) {
                if (buffer != null) buffer.recycle();
                buffer = Bitmap.createBitmap(paddedWidth, h, Bitmap.Config.ARGB_8888);
            }
            ByteBuffer bytes = plane.getBuffer();
            bytes.rewind();
            buffer.copyPixelsFromBuffer(bytes);
            rotation.setRotate(image.getImageInfo().getRotationDegrees());
            rotated = Bitmap.createBitmap(buffer, 0, 0, w, h, rotation, false);
            var input = new BitmapImageBuilder(rotated).build();
            try {
                var hands = tracker.detectForVideo(input, time).landmarks();
                int width = rotated.getWidth(), height = rotated.getHeight();
                TrackedHand a = hands.isEmpty() ? null : new TrackedHand(hands.get(0),width,height);
                TrackedHand b = hands.size() < 2 ? null : new TrackedHand(hands.get(1),width,height);
                // Only discard a result that's been stuck in the UI queue. Inference may
                // take longer on a cold device, especially when two hands enter together.
                long ready = SystemClock.uptimeMillis();
                ui.execute(() -> {
                    if (!closed && SystemClock.uptimeMillis() - ready < 400) output.hands(a, b, time);
                });
            } finally {
                input.close();
                if (rotated == buffer && buffer.isRecycled()) buffer = null;
            }
        } catch (RuntimeException | LinkageError e) {
            fail();
        } finally {
            if (rotated != null && rotated != buffer && !rotated.isRecycled()) rotated.recycle();
            image.close();
        }
    }

    private void fail() {
        ui.execute(() -> { if (!closed) output.failed(); });
    }

    void close() {
        if (closed) return;
        closed = true;
        if (analysis != null) {
            analysis.clearAnalyzer();
            provider.unbind(analysis);
        }
        worker.execute(() -> {
            if (tracker != null) tracker.close();
            if (buffer != null) buffer.recycle();
        });
        worker.shutdown();
    }
}
