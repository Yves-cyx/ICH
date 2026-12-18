package com.yingjian.api.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yingjian.api.model.Models.CraftWork;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface CraftWorkMapper extends BaseMapper<CraftWork> {
    @Select("""
            <script>
            SELECT * FROM craft_work
            WHERE owner_id = #{ownerId}
            <if test="kind != null">AND kind = #{kind}</if>
            ORDER BY created_at DESC, id DESC
            <if test="size != null">LIMIT #{size} OFFSET #{offset}</if>
            </script>
            """)
    List<CraftWork> list(@Param("ownerId") long ownerId, @Param("kind") String kind,
                         @Param("size") Integer size, @Param("offset") long offset);

    @Select("""
            <script>
            SELECT COUNT(*) FROM craft_work
            WHERE owner_id = #{ownerId}
            <if test="kind != null">AND kind = #{kind}</if>
            </script>
            """)
    long countMatches(@Param("ownerId") long ownerId, @Param("kind") String kind);
}
