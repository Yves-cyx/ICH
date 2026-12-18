package com.yingjian.api.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yingjian.api.model.Models.MemberPreferencesRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

public interface PreferencesMapper extends BaseMapper<MemberPreferencesRow> {
    @Insert("""
            INSERT INTO member_preferences (member_id, theme_mode, accent_color, assistant_enabled, response_style)
            VALUES (#{memberId}, #{themeMode}, #{accentColor}, #{assistantEnabled}, #{responseStyle})
            ON DUPLICATE KEY UPDATE
              theme_mode = VALUES(theme_mode),
              accent_color = VALUES(accent_color),
              assistant_enabled = VALUES(assistant_enabled),
              response_style = VALUES(response_style)
            """)
    void upsert(@Param("memberId") long memberId,
                @Param("themeMode") String themeMode,
                @Param("accentColor") String accentColor,
                @Param("assistantEnabled") boolean assistantEnabled,
                @Param("responseStyle") String responseStyle);
}
