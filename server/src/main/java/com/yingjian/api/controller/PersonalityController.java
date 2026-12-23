package com.yingjian.api.controller;

import com.yingjian.api.model.Models.Envelope;
import com.yingjian.api.model.Models.PersonalityAnswers;
import com.yingjian.api.model.Models.PersonalityQuiz;
import com.yingjian.api.model.Models.PersonalityResult;
import com.yingjian.api.service.PersonalityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class PersonalityController {
    private final PersonalityService personalities;

    public PersonalityController(PersonalityService personalities) { this.personalities = personalities; }

    @GetMapping("/api/heritage-personality/questions")
    @Operation(operationId = "getPersonalityQuiz", summary = "读取当前 6 题非遗兴趣画像题库")
    Envelope<PersonalityQuiz> questions() {
        return Envelope.ok(personalities.quiz());
    }

    @GetMapping("/api/me/heritage-personality")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(operationId = "getMyPersonality", summary = "读取当前账号最近一次兴趣画像结果",
            description = "尚未测评时返回成功，data 为 null。")
    Envelope<PersonalityResult> latest(@AuthenticationPrincipal Jwt jwt) {
        return Envelope.ok(personalities.latest(Long.parseLong(jwt.getSubject())));
    }

    @PostMapping("/api/me/heritage-personality")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(operationId = "submitMyPersonalityAnswers", summary = "提交 6 题答案并保存兴趣画像结果")
    Envelope<PersonalityResult> submit(@AuthenticationPrincipal Jwt jwt, @RequestBody PersonalityAnswers input) {
        return Envelope.ok(personalities.submit(Long.parseLong(jwt.getSubject()), input));
    }
}
