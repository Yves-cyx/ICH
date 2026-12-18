package com.yingjian.api.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yingjian.api.model.Models.MemberPersonalityRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

public interface PersonalityMapper extends BaseMapper<MemberPersonalityRow> {
    @Insert("""
            INSERT INTO member_personality (
              member_id, quiz_version, choices_json, scores_json,
              primary_axis, secondary_axis, type_code, title, description, completed_at
            ) VALUES (
              #{memberId}, #{quizVersion}, CAST(#{choicesJson} AS JSON), CAST(#{scoresJson} AS JSON),
              #{primaryAxis}, #{secondaryAxis}, #{typeCode}, #{title}, #{description}, #{completedAt}
            )
            ON DUPLICATE KEY UPDATE
              quiz_version = VALUES(quiz_version),
              choices_json = VALUES(choices_json),
              scores_json = VALUES(scores_json),
              primary_axis = VALUES(primary_axis),
              secondary_axis = VALUES(secondary_axis),
              type_code = VALUES(type_code),
              title = VALUES(title),
              description = VALUES(description),
              completed_at = VALUES(completed_at)
            """)
    void upsert(@Param("memberId") long memberId,
                @Param("quizVersion") String quizVersion,
                @Param("choicesJson") String choicesJson,
                @Param("scoresJson") String scoresJson,
                @Param("primaryAxis") String primaryAxis,
                @Param("secondaryAxis") String secondaryAxis,
                @Param("typeCode") String typeCode,
                @Param("title") String title,
                @Param("description") String description,
                @Param("completedAt") String completedAt);
}
