package com.yingjian.api.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.yingjian.api.model.Models.Envelope;
import com.yingjian.api.model.Models.Preferences;
import com.yingjian.api.service.PreferencesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me/preferences")
@SecurityRequirement(name = "bearerAuth")
public class PreferencesController {
    private final PreferencesService preferences;

    public PreferencesController(PreferencesService preferences) { this.preferences = preferences; }

    @GetMapping
    @Operation(operationId = "getMyPreferences", summary = "读取当前账号的偏好设置")
    Envelope<Preferences> get(@AuthenticationPrincipal Jwt jwt) {
        return Envelope.ok(preferences.get(Long.parseLong(jwt.getSubject())));
    }

    @PatchMapping
    @Operation(operationId = "updateMyPreferences", summary = "局部更新当前账号的偏好设置")
    Envelope<Preferences> patch(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode body) {
        return Envelope.ok(preferences.patch(Long.parseLong(jwt.getSubject()), body));
    }
}
