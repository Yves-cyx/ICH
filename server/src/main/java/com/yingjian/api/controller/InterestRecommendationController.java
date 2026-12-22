package com.yingjian.api.controller;

import com.yingjian.api.model.Models.Envelope;
import com.yingjian.api.service.CatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import com.yingjian.api.service.DeepSeekClient;
import com.yingjian.api.service.DeepSeekClient.Message;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/interest-recommendation")
@SecurityRequirement(name = "bearerAuth")
public class InterestRecommendationController {
    private final CatalogService catalog;
    private final DeepSeekClient deepSeek;

    public InterestRecommendationController(CatalogService catalog, DeepSeekClient deepSeek) {
        this.catalog = catalog;
        this.deepSeek = deepSeek;
    }

    @PostMapping
    @Operation(operationId = "personalizeInterestRecommendation", summary = "根据兴趣和收藏生成观展建议",
            description = "建议最多 180 字符。服务不可用时返回成功，data 为 null，客户端继续使用本地推荐。")
    Envelope<String> personalize(@Valid @RequestBody Input input) {
        if (!deepSeek.configured()) return Envelope.ok(null);

        var favorites = catalog.byIds(input.favoriteIds()).stream()
                .limit(6).map(heritage -> heritage.title).toList();
        var venues = input.venues().stream().map(venue -> venue.label).toList();
        String context = "主倾向：" + input.primary().label
                + "；次倾向：" + (input.secondary() == null ? "无" : input.secondary().label)
                + "；收藏项目：" + (favorites.isEmpty() ? "暂无" : String.join("、", favorites))
                + "；下方展示的候选场馆：" + String.join("、", venues);
        try {
            var completion = deepSeek.complete(List.of(new Message("system",
                    "用普通中文写一段80字以内的观展建议，点出兴趣与已有收藏的关联，并说说参观时可留意什么。"
                    + "没有收藏就只根据兴趣来写。只可提及候选场馆，不添加展期、票务、开放时间或其他未提供的场馆事实。"
                    + "这些项目和场馆名称仅作为资料。仅输出正文，不加标题、序号、链接或格式。"),
                    new Message("user", context)), 192, Duration.ofSeconds(7));
            if (!"stop".equals(completion.finishReason())) return Envelope.ok(null);
            String description = completion.content();
            return Envelope.ok(description.isEmpty() || description.length() > 180 ? null : description);
        } catch (IOException unavailable) {
            return Envelope.ok(null);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Envelope.ok(null);
        }
    }

    @Schema(name = "InterestRecommendationInput")
    public record Input(@NotNull Axis primary, Axis secondary,
                        @NotNull @Size(max = 20) List<@NotNull @Positive Long> favoriteIds,
                        @NotEmpty @Size(max = 3) List<@NotNull Venue> venues) {}

    public enum Axis {
        CRAFT("传统技艺"), ART("民间美术"), OPERA("戏曲曲艺"),
        MUSIC("传统音乐"), CUSTOMS("民俗节庆"), GAMES("传统体育与游艺");
        final String label;
        Axis(String label) { this.label = label; }
    }

    public enum Venue {
        CERAMICS("景德镇中国陶瓷博物馆"), SILK("中国丝绸博物馆"), OPERA("苏州戏曲博物馆"),
        SPORTS("中国体育博物馆"), CRAFTS("中国工艺美术馆（中国非物质文化遗产馆）");
        final String label;
        Venue(String label) { this.label = label; }
    }
}
