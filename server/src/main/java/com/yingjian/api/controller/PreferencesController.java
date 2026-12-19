package com.yingjian.api.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.yingjian.api.model.Models.Envelope;
import com.yingjian.api.model.Models.Preferences;
import com.yingjian.api.service.PreferencesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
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

    // Document the sparse PATCH payload separately from the complete GET response.
    // JsonNode below lets the service distinguish an omitted field from explicit null.
    @Schema(minProperties = 1, additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record PreferencesPatch(AppearancePatch appearance, AssistantPatch assistant) {}

    @Schema(minProperties = 1, additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record AppearancePatch(
            @Schema(allowableValues = {"system", "light", "dark"}) String themeMode,
            @Schema(allowableValues = {"cinnabar", "indigo", "amber"}) String accentColor) {}

    @Schema(minProperties = 1, additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record AssistantPatch(Boolean enabled,
            @Schema(allowableValues = {"brief", "detailed"}) String responseStyle) {}

    @GetMapping
    @Operation(operationId = "getMyPreferences", summary = "读取当前账号的偏好设置")
    Envelope<Preferences> get(@AuthenticationPrincipal Jwt jwt) {
        return Envelope.ok(preferences.get(Long.parseLong(jwt.getSubject())));
    }

    @PatchMapping
    @Operation(operationId = "updateMyPreferences", summary = "局部更新当前账号的偏好设置",
            description = "只提交要修改的字段，至少一项。不能传入空对象或 null，成功时返回完整设置。",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = PreferencesPatch.class))))
    Envelope<Preferences> patch(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode body) {
        return Envelope.ok(preferences.patch(Long.parseLong(jwt.getSubject()), body));
    }
}
