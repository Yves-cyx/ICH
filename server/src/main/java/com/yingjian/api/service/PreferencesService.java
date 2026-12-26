package com.yingjian.api.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.yingjian.api.mapper.PreferencesMapper;
import com.yingjian.api.model.Models.Appearance;
import com.yingjian.api.model.Models.Assistant;
import com.yingjian.api.model.Models.MemberPreferencesRow;
import com.yingjian.api.model.Models.Preferences;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PreferencesService {
    private static final Set<String> ROOT_KEYS = Set.of("appearance", "assistant");
    private static final Set<String> APPEARANCE_KEYS = Set.of("themeMode", "accentColor");
    private static final Set<String> ASSISTANT_KEYS = Set.of("enabled", "responseStyle");
    private static final Set<String> THEME_MODES = Set.of("system", "light", "dark");
    private static final Set<String> ACCENT_COLORS = Set.of("cinnabar", "indigo", "amber");
    private static final Set<String> RESPONSE_STYLES = Set.of("brief", "detailed");

    private final PreferencesMapper preferences;

    public PreferencesService(PreferencesMapper preferences) { this.preferences = preferences; }

    public Preferences get(long memberId) {
        MemberPreferencesRow row = preferences.selectById(memberId);
        if (row == null) {
            return new Preferences(new Appearance("system", "cinnabar"), new Assistant(true, "brief"));
        }
        return new Preferences(
                new Appearance(
                        row.themeMode == null ? "system" : row.themeMode,
                        row.accentColor == null ? "cinnabar" : row.accentColor),
                new Assistant(
                        !Boolean.FALSE.equals(row.assistantEnabled),
                        row.responseStyle == null ? "brief" : row.responseStyle));
    }

    @Transactional
    public Preferences patch(long memberId, JsonNode body) {
        if (body == null || !body.isObject() || body.isEmpty()) {
            throw badRequest("请至少提交一个偏好设置字段");
        }
        Preferences current = get(memberId);
        String themeMode = current.appearance().themeMode();
        String accentColor = current.appearance().accentColor();
        boolean enabled = current.assistant().enabled();
        String responseStyle = current.assistant().responseStyle();

        Iterator<Map.Entry<String, JsonNode>> rootFields = body.fields();
        while (rootFields.hasNext()) {
            var entry = rootFields.next();
            String key = entry.getKey();
            JsonNode value = entry.getValue();
            if (!ROOT_KEYS.contains(key)) {
                throw badRequest("不支持的偏好设置分组：" + key);
            }
            if (value == null || !value.isObject() || value.isEmpty()) {
                throw badRequest("分组 " + key + " 须为非空对象");
            }
            if ("appearance".equals(key)) {
                Iterator<Map.Entry<String, JsonNode>> fields = value.fields();
                while (fields.hasNext()) {
                    var field = fields.next();
                    String fk = field.getKey();
                    JsonNode fv = field.getValue();
                    if (!APPEARANCE_KEYS.contains(fk)) throw badRequest("不支持的外观设置字段：" + fk);
                    if ("themeMode".equals(fk)) {
                        themeMode = readEnum(fv, THEME_MODES, "themeMode 仅支持 system、light 或 dark");
                    } else {
                        accentColor = readEnum(fv, ACCENT_COLORS, "accentColor 仅支持 cinnabar、indigo 或 amber");
                    }
                }
            } else {
                Iterator<Map.Entry<String, JsonNode>> fields = value.fields();
                while (fields.hasNext()) {
                    var field = fields.next();
                    String fk = field.getKey();
                    JsonNode fv = field.getValue();
                    if (!ASSISTANT_KEYS.contains(fk)) throw badRequest("不支持的助手设置字段：" + fk);
                    if ("enabled".equals(fk)) {
                        if (fv == null || !fv.isBoolean()) throw badRequest("enabled 必须是布尔值");
                        enabled = fv.asBoolean();
                    } else {
                        responseStyle = readEnum(fv, RESPONSE_STYLES, "responseStyle 仅支持 brief 或 detailed");
                    }
                }
            }
        }
        preferences.upsert(memberId, themeMode, accentColor, enabled, responseStyle);
        return new Preferences(new Appearance(themeMode, accentColor), new Assistant(enabled, responseStyle));
    }

    private String readEnum(JsonNode node, Set<String> allowed, String message) {
        if (node == null || !node.isTextual() || !allowed.contains(node.asText())) {
            throw badRequest(message);
        }
        return node.asText();
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
