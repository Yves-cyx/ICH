package com.yingjian.feiyi.ui;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;
import com.yingjian.feiyi.BuildConfig;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.data.Models.ChatAnswer;
import com.yingjian.feiyi.data.Models.ChatTurn;
import com.yingjian.feiyi.data.Repository;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AssistantViewModel extends AndroidViewModel {
    private static final int HISTORY_LIMIT = 13;
    private static final int DISPLAY_LIMIT = 61;
    // Only completed turns, in process memory, separated by account and topic.
    private static final java.util.LinkedHashMap<String,List<ChatTurn>> history =
            new java.util.LinkedHashMap<>(8, .75f, true);
    private String conversation, prefix;
    final MutableLiveData<String> partial = new MutableLiveData<>("");

    List<String> topics() {
        var list = new ArrayList<String>();
        for (String key : history.keySet())
            if (key.startsWith(prefix)) list.add(key.substring(prefix.length()));
        Collections.reverse(list);
        return list;
    }

    void clearMine() {
        if (sending) return;
        history.keySet().removeIf(key -> key.startsWith(prefix));
        startOver();
    }
    private GuideTopic topic;
    private String owner;
    private boolean guest;
    static void clearHistory() { history.clear(); }

    void bind(String owner, GuideTopic current) {
        if (conversation != null) return;
        topic = current;
        this.owner = owner;
        guest = owner == null || "guest".equals(owner);
        prefix = owner + "|";
        conversation = prefix + current.title();
        List<ChatTurn> previous = history.get(conversation);
        if (previous != null) {
            turns.addAll(previous);
            publish();
        }
    }

    void startOver() {
        if (sending) return;
        history.remove(conversation);
        turns.clear();
        error = null;
        truncated = sessionExpired = false;
        publish();
    }

    record State(List<ChatTurn> turns, boolean sending, String error, boolean sessionExpired, boolean truncated) {}

    final MutableLiveData<State> state = new MutableLiveData<>(new State(
            Collections.emptyList(), false, null, false, false));
    private final ArrayList<ChatTurn> turns = new ArrayList<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean sending;
    private boolean sessionExpired;
    private boolean truncated;
    private String error;
    private boolean closed;

    public AssistantViewModel(@NonNull Application application) { super(application); }

    void send(String question) {
        String text = question.trim();
        if (sending || error != null || sessionExpired || text.isEmpty() || text.length() > 500) return;
        turns.add(new ChatTurn("user", text));
        if (turns.size() > DISPLAY_LIMIT) turns.subList(0, 2).clear();
        request();
    }

    void retry() {
        if (sending || sessionExpired || error == null) return;
        request();
    }

    String editLastQuestion() {
        if (sending || sessionExpired || error == null || turns.isEmpty()) return "";
        String question = turns.remove(turns.size() - 1).content;
        error = null;
        publish();
        return question;
    }

    private void request() {
        sending = true;
        error = null;
        truncated = false;
        publish();
        String questionText = turns.get(turns.size() - 1).content;
        List<ChatTurn> recent = GuideLibrary.onlineContext(turns, HISTORY_LIMIT);
        if (topic != null && !topic.title().isEmpty()) {
            String question = recent.get(0).content;
            String contextual = topic.contextualize(question);
            if (contextual.length() <= 500) recent.set(0, new ChatTurn("user", contextual));
        }
        worker.execute(() -> {
            try {
                ChatAnswer answer;
                boolean local = false;
                if (BuildConfig.DIRECT_AI_TEST) {
                    answer = DirectDeepSeek.chat(recent, text -> main.post(() -> {
                        if (!closed && sending) partial.setValue(text);
                    }));
                } else {
                    try (var repository = new Repository(getApplication())) {
                        var preferences = repository.cachedPreferences();
                        boolean detailed = "detailed".equals(preferences.responseStyle());
                        local = guest || !preferences.assistantEnabled();
                        answer = null;
                        if (!local) {
                            String token = repository.session();
                            if (token.isEmpty() || !repository.localFavoriteAccount(token).equals(owner)) {
                                main.post(() -> failed(getApplication().getString(R.string.assistant_login_expired), true));
                                return;
                            }
                            int last = recent.size() - 1;
                            String question = recent.get(last).content;
                            String style = detailed ? "请分点详细讲解。" : "请简洁回答。";
                            recent.set(last, new ChatTurn("user", question + "\n" + style));
                            try {
                                answer = repository.chat(token, recent);
                            } catch (Repository.Failure failure) {
                                if (failure.status < 500) throw failure;
                                local = true;
                            } catch (IOException offline) {
                                local = true;
                            }
                        }
                        if (local) {
                            answer = new ChatAnswer();
                            answer.content = GuideLibrary.find(repository.cachedCatalog(), topic, questionText, detailed);
                        }
                    }
                }
                if (answer == null || answer.content == null || answer.content.trim().isEmpty()) {
                    main.post(() -> failed(getApplication().getString(R.string.assistant_no_answer), false));
                    return;
                }
                ChatAnswer result = answer;
                boolean extract = local;
                main.post(() -> {
                    if (closed) return;
                    turns.add(new ChatTurn("assistant", result.content, extract));
                    if (conversation != null) {
                        history.put(conversation, new ArrayList<>(turns));
                        while (history.size() > 8) history.remove(history.keySet().iterator().next());
                    }
                    truncated = result.truncated;
                    sending = false;
                    publish();
                });
            } catch (DirectDeepSeek.Failure failure) {
                int message = switch (failure.status) {
                    case 401, 403 -> R.string.assistant_direct_key_invalid;
                    case 402 -> R.string.assistant_direct_balance;
                    case 429 -> R.string.assistant_direct_rate_limit;
                    default -> R.string.assistant_network_error;
                };
                main.post(() -> failed(getApplication().getString(message), false));
            } catch (Repository.Failure failure) {
                boolean expired = failure.status == 401 || failure.status == 403;
                main.post(() -> failed(expired ? getApplication().getString(R.string.assistant_login_expired)
                        : failure.getMessage(), expired));
            } catch (IOException unavailable) {
                main.post(() -> failed(getApplication().getString(R.string.assistant_network_error), false));
            }
        });
    }

    private void failed(String message, boolean expired) {
        if (closed) return;
        error = message;
        sessionExpired = expired;
        sending = false;
        publish();
    }

    private void publish() {
        if (!sending) partial.setValue("");
        state.setValue(new State(new ArrayList<>(turns), sending, error, sessionExpired, truncated));
    }

    @Override protected void onCleared() {
        closed = true;
        worker.shutdownNow();
        super.onCleared();
    }
}
