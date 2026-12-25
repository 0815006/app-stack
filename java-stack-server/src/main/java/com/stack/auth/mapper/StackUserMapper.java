package com.stack.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.stack.auth.entity.StackUserEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 用户数据访问。更新语句均不包含员工号，保证员工号注册后不可修改。
 */
@Mapper
public interface StackUserMapper extends BaseMapper<StackUserEntity> {

    @Select("SELECT * FROM stack_user WHERE emp_no = #{empNo} LIMIT 1")
    StackUserEntity selectByEmpNo(@Param("empNo") String empNo);

    @Update("""
            UPDATE stack_user
            SET failed_login_count = #{failedLoginCount},
                locked_until = #{lockedUntil},
                update_time = CURRENT_TIMESTAMP(3)
            WHERE id = #{userId} AND status = 'ACTIVE'
            """)
    int updateLoginFailure(@Param("userId") String userId,
                           @Param("failedLoginCount") int failedLoginCount,
                           @Param("lockedUntil") LocalDateTime lockedUntil);

    @Update("""
            UPDATE stack_user
            SET failed_login_count = 0,
                locked_until = NULL,
                last_login_time = #{loginTime},
                update_time = CURRENT_TIMESTAMP(3)
            WHERE id = #{userId} AND status = 'ACTIVE'
            """)
    int updateLoginSuccess(@Param("userId") String userId,
                           @Param("loginTime") LocalDateTime loginTime);

    @Update("""
            UPDATE stack_user
            SET password_hash = #{passwordHash},
                password_version = password_version + 1,
                password_changed_time = #{changedTime},
                failed_login_count = 0,
                locked_until = NULL,
                update_time = CURRENT_TIMESTAMP(3)
            WHERE id = #{userId}
            """)
    int updatePassword(@Param("userId") String userId,
                       @Param("passwordHash") String passwordHash,
                       @Param("changedTime") LocalDateTime changedTime);

    @Update("""
            UPDATE stack_user
            SET status = #{status}, update_time = CURRENT_TIMESTAMP(3)
            WHERE id = #{userId}
            """)
    int updateStatus(@Param("userId") String userId, @Param("status") String status);
}
