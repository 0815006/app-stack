package com.stack.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.stack.auth.entity.AuthChallengeEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 一次性挑战值数据访问。
 */
@Mapper
public interface AuthChallengeMapper extends BaseMapper<AuthChallengeEntity> {

    @Update("""
            UPDATE auth_challenge
            SET used_at = #{now}
            WHERE token_hash = #{tokenHash}
              AND purpose = #{purpose}
              AND used_at IS NULL
              AND expires_at > #{now}
            """)
    int consume(@Param("tokenHash") String tokenHash,
                @Param("purpose") String purpose,
                @Param("now") LocalDateTime now);

    @Update("""
            UPDATE auth_challenge
            SET used_at = #{now}
            WHERE token_hash = #{tokenHash}
              AND purpose = #{purpose}
              AND ((#{userId} IS NULL AND user_id IS NULL) OR user_id = #{userId})
              AND used_at IS NULL
              AND expires_at > #{now}
            """)
    int consumeBound(@Param("tokenHash") String tokenHash,
                     @Param("purpose") String purpose,
                     @Param("userId") String userId,
                     @Param("now") LocalDateTime now);
}
