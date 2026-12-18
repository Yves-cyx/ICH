package com.yingjian.api.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yingjian.api.mapper.HeritageMapper;
import com.yingjian.api.model.Models.Heritage;
import com.yingjian.api.model.Models.HeritageExperience;
import com.yingjian.api.model.Models.HeritagePage;
import com.yingjian.api.model.Models.HeritageRow;
import com.yingjian.api.model.Models.HeritageSource;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CatalogService {
    private static final Set<String> CATEGORIES = Set.of("表演", "工艺", "音乐");
    private static final TypeReference<List<HeritageSource>> SOURCES_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<HeritageExperience>> EXPERIENCES_TYPE = new TypeReference<>() {};

    private final HeritageMapper heritage;
    private final ObjectMapper json;

    public CatalogService(HeritageMapper heritage, ObjectMapper json) {
        this.heritage = heritage;
        this.json = json;
    }

    public HeritagePage search(String keyword, String category, String page, String size) {
        String term = keyword == null ? "" : keyword.strip();
        if (term.length() > 80) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "关键词最多 80 个字符");
        }
        if (category != null && !CATEGORIES.contains(category)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择有效的非遗类别");
        }
        Pagination pagination = Pagination.of(page, size);
        // 用户输入的 LIKE 通配符按普通字符处理，外层百分号用于包含匹配。
        String pattern = term.isEmpty() ? null
                : "%" + term.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        var items = toHeritageList(heritage.search(pattern, category, pagination.size(), pagination.offset()));
        Long total = pagination.enabled() ? heritage.countMatches(pattern, category) : null;
        return new HeritagePage(items, total);
    }

    public List<Heritage> byIds(List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        return toHeritageList(heritage.selectList(Wrappers.<HeritageRow>query().in("id", ids).orderByAsc("id")));
    }

    public Heritage detail(long id) {
        HeritageRow entry = heritage.selectById(id);
        if (entry == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "该非遗项目不存在");
        return toHeritage(entry);
    }

    public List<Heritage> toHeritageList(List<HeritageRow> rows) {
        return rows.stream().map(this::toHeritage).toList();
    }

    public Heritage toHeritage(HeritageRow row) {
        Heritage item = new Heritage();
        item.id = row.id;
        item.title = row.title;
        item.category = row.category;
        item.region = row.region;
        item.summary = row.summary;
        item.description = row.description;
        item.artKey = row.artKey;
        item.coverUrl = row.coverUrl;
        item.features = row.features != null && !row.features.isBlank() ? row.features : null;
        item.background = row.background != null && !row.background.isBlank() ? row.background : null;
        item.sources = parseList(row.sources, SOURCES_TYPE);
        item.experiences = parseList(row.experiences, EXPERIENCES_TYPE);
        return item;
    }

    private <T> List<T> parseList(String raw, TypeReference<List<T>> type) {
        if (raw == null || raw.isBlank()) return List.of();
        try {
            List<T> parsed = json.readValue(raw, type);
            return parsed == null ? List.of() : parsed;
        } catch (IOException malformed) {
            return List.of();
        }
    }
}
