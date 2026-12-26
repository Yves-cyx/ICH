package com.yingjian.feiyi.ui;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.yingjian.feiyi.R;
import java.util.List;

/** Prefer the system's own dictation window. Some devices expose only a recognition service. */
final class GuideDictation {
    private final AppCompatActivity activity;
    private final EditText question;
    private final ActivityResultLauncher<Intent> window;
    private final ActivityResultLauncher<String> permission;
    private Session active;
    private Snackbar retry;

    GuideDictation(AppCompatActivity activity, EditText question) {
        this.activity = activity;
        this.question = question;
        window = activity.registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (!question.isEnabled()) return;
            Intent data = result.getData();
            var results = result.getResultCode() == Activity.RESULT_OK && data != null
                    ? data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) : null;
            // Some providers publish a recognition activity but immediately return without
            // text. Cancellation must never start a second recording without a user action.
            if (!insert(results)) {
                if (SpeechRecognizer.isRecognitionAvailable(activity) || onDeviceAvailable()) {
                    retry = Snackbar.make(question, R.string.dictation_no_result, Snackbar.LENGTH_LONG)
                            .setAnchorView(question)
                            .setAction(R.string.dictation_retry, v -> {
                                if (question.isEnabled() && active == null) start(false);
                            });
                    retry.show();
                } else if (result.getResultCode() != Activity.RESULT_CANCELED) {
                    keyboard(R.string.dictation_empty);
                }
            }
        });
        permission = activity.registerForActivityResult(new ActivityResultContracts.RequestPermission(), allowed -> {
            if (!question.isEnabled()) return;
            if (allowed) listen();
            else keyboard(R.string.dictation_permission);
        });
    }

    private Intent request() {
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                .putExtra(RecognizerIntent.EXTRA_PROMPT, activity.getString(R.string.dictation_prompt));
    }

    void start() {
        if (!question.isEnabled() || active != null) return;
        if (retry != null) retry.dismiss();
        boolean hasWindow = request().resolveActivity(activity.getPackageManager()) != null;
        start(hasWindow);
    }

    private void start(boolean hasWindow) {
        boolean service = SpeechRecognizer.isRecognitionAvailable(activity) || onDeviceAvailable();
        boolean granted = activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        switch (Dictation.route(hasWindow, service, granted)) {
            case SYSTEM_WINDOW -> {
                try {
                    window.launch(request());
                } catch (ActivityNotFoundException | SecurityException unavailable) {
                    start(false);
                }
            }
            case KEYBOARD -> keyboard(R.string.dictation_unavailable);
            case REQUEST_PERMISSION -> permission.launch(Manifest.permission.RECORD_AUDIO);
            case RECOGNIZER -> listen();
        }
    }

    private boolean onDeviceAvailable() {
        return Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(activity);
    }

    private void listen() {
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            keyboard(R.string.dictation_permission);
            return;
        }
        try {
            SpeechRecognizer recognizer = Build.VERSION.SDK_INT >= 31
                    && !SpeechRecognizer.isRecognitionAvailable(activity) && onDeviceAvailable()
                    ? SpeechRecognizer.createOnDeviceSpeechRecognizer(activity)
                    : SpeechRecognizer.createSpeechRecognizer(activity);
            active = new Session(recognizer);
            active.begin();
        } catch (SecurityException denied) {
            cancel();
            keyboard(R.string.dictation_permission);
        } catch (UnsupportedOperationException | IllegalStateException unavailable) {
            cancel();
            keyboard(R.string.dictation_unavailable);
        }
    }

    void cancel() {
        if (retry != null) {
            retry.dismiss();
            retry = null;
        }
        if (active == null) return;
        Session old = active;
        active = null;
        question.removeCallbacks(old.timeout);
        old.recognizer.cancel();
        old.recognizer.destroy();
        old.dialog.dismiss();
    }

    private void keyboard(int message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
        question.requestFocus();
        question.post(() -> {
            if (question.hasFocus() && question.isAttachedToWindow()) {
                activity.getSystemService(InputMethodManager.class).showSoftInput(question, 0);
            }
        });
    }

    private boolean insert(List<String> results) {
        if (!question.isEnabled()) return false;
        var draft = question.getText();
        var edit = Dictation.edit(draft.length(), question.getSelectionStart(), question.getSelectionEnd(), results);
        if (edit == null) return false;
        if (!edit.text().isEmpty()) {
            draft.replace(edit.start(), edit.end(), edit.text());
            question.requestFocus();
            question.setSelection(edit.start() + edit.text().length());
        }
        if (edit.truncated()) Toast.makeText(activity, R.string.dictation_limit, Toast.LENGTH_SHORT).show();
        return true;
    }

    private final class Session implements RecognitionListener {
        final SpeechRecognizer recognizer;
        final Runnable timeout = () -> onError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT);
        final AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.dictation_title)
                .setMessage(R.string.dictation_connecting)
                .setNegativeButton(R.string.cancel, (d, which) -> cancel())
                .setOnCancelListener(d -> cancel())
                .create();

        Session(SpeechRecognizer recognizer) { this.recognizer = recognizer; }

        void begin() {
            dialog.show();
            recognizer.setRecognitionListener(this);
            question.postDelayed(timeout, 25_000);
            recognizer.startListening(request());
        }

        @Override public void onReadyForSpeech(Bundle params) {
            if (active == this) dialog.setMessage(activity.getText(R.string.dictation_prompt));
        }

        @Override public void onEndOfSpeech() {
            if (active == this) dialog.setMessage(activity.getText(R.string.dictation_processing));
        }

        @Override public void onResults(Bundle results) {
            if (active != this) return;
            cancel();
            if (question.isEnabled() && !insert(results == null ? null
                    : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))) {
                keyboard(R.string.dictation_empty);
            }
        }

        @Override public void onError(int error) {
            if (active != this) return;
            cancel();
            keyboard(switch (error) {
                case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.dictation_permission;
                case SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH -> R.string.dictation_empty;
                case SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> R.string.dictation_network;
                case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                        R.string.dictation_language;
                case SpeechRecognizer.ERROR_AUDIO -> R.string.dictation_audio;
                case SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_TOO_MANY_REQUESTS ->
                        R.string.dictation_busy;
                case SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
                        SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT,
                        SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS -> R.string.dictation_unavailable;
                default -> R.string.dictation_unavailable;
            });
        }

        @Override public void onBeginningOfSpeech() {}
        @Override public void onRmsChanged(float rmsdB) {}
        @Override public void onBufferReceived(byte[] buffer) {}
        @Override public void onPartialResults(Bundle partialResults) {}
        @Override public void onEvent(int eventType, Bundle params) {}
    }
}
