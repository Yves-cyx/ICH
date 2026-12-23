package com.yingjian.feiyi.ui;

import android.app.Activity;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.widget.Toast;
import java.util.Locale;
import java.util.function.Consumer;

public final class GuideVoice {
    private final Activity activity;
    private TextToSpeech engine;
    private String pending;
    private int sequence;
    private boolean ready;
    public Consumer<Boolean> onChange = active -> {};

    public GuideVoice(Activity activity) { this.activity = activity; }

    public boolean active() { return pending != null; }

    public void toggle(String reply) {
        boolean same = reply.equals(pending);
        stop();
        if (same || reply.isEmpty()) return;
        pending = reply;
        onChange.accept(true);
        if (ready) speak();
        else if (engine == null) {
            engine = new TextToSpeech(activity.getApplicationContext(), result ->
                    activity.getWindow().getDecorView().post(() -> init(result)));
        }
    }

    private void init(int status) {
        if (engine == null) return;
        if (status != TextToSpeech.SUCCESS || engine.setLanguage(Locale.SIMPLIFIED_CHINESE) < 0) {
            if (pending != null) unavailable();
            engine.shutdown();
            engine = null;
            return;
        }
        ready = true;
        engine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {}
            @Override public void onDone(String id) { finish(id,false); }
            @Override public void onError(String id) { finish(id,true); }
            private void finish(String id,boolean error) {
                activity.runOnUiThread(() -> {
                    if (!String.valueOf(sequence).equals(id)) return;
                    if (error) unavailable(); else stop();
                });
            }
        });
        if (pending != null) speak();
    }

    private void speak() {
        int limit = TextToSpeech.getMaxSpeechInputLength() - 1;
        for (int i=0; i<pending.length(); i+=limit) {
            int end = Math.min(pending.length(),i+limit);
            String id = end == pending.length() ? String.valueOf(sequence) : sequence+"-"+i;
            if (engine.speak(pending.substring(i,end),TextToSpeech.QUEUE_ADD,null,id)==TextToSpeech.ERROR) {
                unavailable();
                return;
            }
        }
    }

    private void unavailable() {
        stop();
        Toast.makeText(activity,"无法朗读，请检查系统中文语音引擎",Toast.LENGTH_SHORT).show();
    }

    public void stop() {
        sequence++;
        pending = null;
        if (ready) engine.stop();
        if (onChange != null) onChange.accept(false);
    }

    public void close() {
        stop();
        if (engine != null) engine.shutdown();
        engine = null;
        ready = false;
    }
}
