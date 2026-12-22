package com.yingjian.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class DeepSeekClient {
    private final ObjectMapper json;
    private final String key;
    private final URI endpoint;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    public DeepSeekClient(ObjectMapper json, @Value("${DEEPSEEK_API_KEY:}") String key,
            @Value("${DEEPSEEK_API_URL:https://api.deepseek.com/chat/completions}") URI endpoint) {
        this.json = json;
        this.key = key.trim();
        this.endpoint = endpoint;
    }

    public boolean configured() { return !key.isEmpty(); }

    public Completion complete(List<Message> messages, int maxTokens, Duration timeout)
            throws IOException, InterruptedException {
        var body = Map.of("model", "deepseek-flash", "max_tokens", maxTokens,
                "thinking", Map.of("type", "disabled"), "messages", messages);
        var request = HttpRequest.newBuilder(endpoint).timeout(timeout)
                .header("Authorization", "Bearer " + key).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("DeepSeek HTTP " + response.statusCode());
        var choice = json.readTree(response.body()).path("choices").path(0);
        return new Completion(choice.path("message").path("content").asText("").trim(),
                choice.path("finish_reason").asText());
    }

    public record Message(String role, String content) {}
    public record Completion(String content, String finishReason) {}
}
