package com.yingjian.api.controller;

import com.yingjian.api.model.Models.Envelope;
import com.yingjian.api.service.DeepSeekClient;
import com.yingjian.api.service.DeepSeekClient.Message;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/ai/chat")
@SecurityRequirement(name = "bearerAuth")
public class AssistantController {
    private static final String INSTRUCTIONS = """
            你是「遗境智游」的非遗助手小影。用平实的中文解答关于中国非遗、传统手艺、
            戏曲曲艺、民俗和参观体验的问题。先回答重点，再给适量细节，推荐观展时说明可以看什么。
            无法确定具体展期、票务、在展内容或开放时间时，请明确说明，并建议查看场馆官方信息。
            不编造资料、链接或引文。简短回应寒暄。遇到明显无关的问题，把话题引回非遗。
            """;
    private final DeepSeekClient deepSeek;

    public AssistantController(DeepSeekClient deepSeek) { this.deepSeek = deepSeek; }

    @PostMapping
    @Operation(operationId = "chat", summary = "小影问答")
    Envelope<ChatAnswer> chat(@Valid @RequestBody ChatInput input) {
        if (input.messages().size() % 2 == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "最后一条消息应为你的问题。");
        }
        var conversation = new ArrayList<Message>();
        conversation.add(new Message("system", INSTRUCTIONS));
        for (int index = 0; index < input.messages().size(); index++) {
            var item = input.messages().get(index);
            String expectedRole = index % 2 == 0 ? "user" : "assistant";
            if (!expectedRole.equals(item.role())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请按问答顺序提交消息。");
            }
            conversation.add(new Message(expectedRole, item.content().trim()));
        }
        if (!deepSeek.configured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "小影问答服务暂未配置。");
        }
        try {
            var answer = deepSeek.complete(conversation, 650, Duration.ofSeconds(20));
            boolean truncated = "length".equals(answer.finishReason());
            if (answer.content().isEmpty() || !("stop".equals(answer.finishReason()) || truncated)) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "小影暂时无法回答，请稍后重试。");
            }
            String text = answer.content();
            if (text.length() > 2500) {
                int end = Character.isHighSurrogate(text.charAt(2499)) ? 2499 : 2500;
                return Envelope.ok(new ChatAnswer(text.substring(0, end), true));
            }
            return Envelope.ok(new ChatAnswer(text, truncated));
        } catch (HttpTimeoutException timeout) {
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "小影回复超时，请重试。");
        } catch (IOException unavailable) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "小影暂时无法连接，请稍后重试。");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "小影暂时无法回答，请稍后重试。");
        }
    }

    public record ChatInput(@NotNull @Size(min = 1, max = 13)
                            List<@NotNull @Valid ChatTurn> messages) {}
    public record ChatTurn(@NotBlank @Pattern(regexp = "user|assistant") String role,
                           @NotBlank @Size(max = 2500) String content) {}
    public record ChatAnswer(String content, boolean truncated) {}
}
