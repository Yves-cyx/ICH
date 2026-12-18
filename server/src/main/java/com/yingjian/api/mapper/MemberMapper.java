package com.yingjian.api.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yingjian.api.model.Models.Member;
import org.apache.ibatis.annotations.Select;

public interface MemberMapper extends BaseMapper<Member> {
    @Select("SELECT token_version FROM member WHERE id = #{id}")
    Long selectTokenVersion(long id);
}
