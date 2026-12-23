package com.yingjian.feiyi.ui;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import com.yingjian.feiyi.data.Models.ChatAnswer;
import com.yingjian.feiyi.data.Models.ChatTurn;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;

final class DirectDeepSeek {
    private static final String URL = "https://api.deepseek.com/chat/completions";
    private static final String ASSISTANT_PROMPT = "你是遗境智游的非遗助手小影。用平实的中文回答关于中国非遗、传统手艺、"
            + "戏曲曲艺、民俗和参观体验的问题。先回答重点，再给适量细节。"
            + "无法确定展期、票务、展览内容或开放时间时，请读者查阅场馆官方信息。"
            + "避免编造资料、链接或引文。遇到明显无关的问题，把话题引回非遗。";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final Gson GSON = new Gson();
    private static final OkHttpClient HTTP = new OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS)
            .readTimeout(23, TimeUnit.SECONDS).followRedirects(false).build();
    private static volatile String key = "";

    private DirectDeepSeek() {}

    static boolean configured() { return !key.isEmpty(); }

    static void setKey(String value) { key = value.trim(); }

    static ChatAnswer chat(List<ChatTurn> history, java.util.function.Consumer<String> progress) throws IOException {
        var messages = new ArrayList<ChatTurn>(history.size() + 1);
        messages.add(new ChatTurn("system", ASSISTANT_PROMPT));
        messages.addAll(history);
        return complete(messages, 650, progress);
    }

    static ChatAnswer complete(List<ChatTurn> messages, int maxTokens) throws IOException {
        return complete(messages,maxTokens,null);
    }

    private static ChatAnswer complete(List<ChatTurn> messages,int maxTokens,
                                       java.util.function.Consumer<String> progress) throws IOException {
        String credential = key;
        if (credential.isEmpty()) throw new Failure(401);
        var payload = Map.of("model", "deepseek-flash", "max_tokens", maxTokens,
                "thinking", Map.of("type", "disabled"), "messages", messages, "stream", progress != null);
        var request = new Request.Builder().url(URL).header("Authorization", "Bearer " + credential)
                .post(RequestBody.create(GSON.toJson(payload), JSON)).build();
        try (var response = HTTP.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new Failure(response.code());
            var body = response.body();
            if (body == null) throw new IOException("Empty provider response");
            if (progress != null && !response.header("Content-Type","").contains("application/json"))
                return readStream(body.source(),progress);
            Completion completion;
            try {
                completion = GSON.fromJson(body.charStream(), Completion.class);
            } catch (com.google.gson.JsonParseException malformed) {
                throw new IOException("Invalid provider response", malformed);
            }
            if (completion == null || completion.choices == null || completion.choices.isEmpty()) {
                throw new IOException("Missing provider choices");
            }
            Choice choice = completion.choices.get(0);
            ChatAnswer answer = new ChatAnswer();
            if (choice != null && choice.message != null) {
                answer.content = choice.message.content;
                answer.truncated = "length".equals(choice.finishReason);
            }
            return answer;
        }
    }

    static ChatAnswer readStream(okio.BufferedSource source, java.util.function.Consumer<String> progress)
            throws IOException {
        var text = new StringBuilder();
        ChatAnswer answer = new ChatAnswer();
        long next = 0;
        String line;
        while ((line = source.readUtf8Line()) != null) {
            if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException();
            if (!line.startsWith("data:")) continue;
            String payload = line.substring(5).trim();
            if (payload.equals("[DONE]")) {
                answer.content = text.toString();
                return answer;
            }
            try {
                Completion event = GSON.fromJson(payload,Completion.class);
                if (event == null || event.choices == null) throw new IOException("Invalid stream");
                if (event.choices.isEmpty()) continue;
                Choice part = event.choices.get(0);
                if (part == null) throw new IOException("Missing delta");
                if ("length".equals(part.finishReason)) answer.truncated = true;
                if (part.delta == null || part.delta.content == null || part.delta.content.isEmpty()) continue;
                text.append(part.delta.content);
                long now = System.nanoTime();
                if (now >= next) {
                    progress.accept(text.toString());
                    next = now + 90_000_000L;
                }
            } catch (com.google.gson.JsonParseException invalid) {
                throw new IOException("Invalid stream",invalid);
            }
        }
        throw new IOException("Interrupted stream");
    }

    static final class Failure extends IOException {
        final int status;
        Failure(int status) { this.status = status; }
    }

    private static final class Completion { List<Choice> choices; }
    private static final class Choice {
        ChatTurn message, delta;
        @SerializedName("finish_reason") String finishReason;
    }
}
