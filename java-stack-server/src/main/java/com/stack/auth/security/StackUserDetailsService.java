package com.stack.auth.security;

import com.stack.auth.entity.StackUserEntity;
import com.stack.auth.mapper.StackUserMapper;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * 按唯一员工号加载登录用户。
 */
@Service
public class StackUserDetailsService implements UserDetailsService {

    private final StackUserMapper userMapper;

    public StackUserDetailsService(StackUserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public UserDetails loadUserByUsername(String empNo) throws UsernameNotFoundException {
        StackUserEntity user = userMapper.selectByEmpNo(empNo);
        if (user == null) {
            throw new UsernameNotFoundException("员工号或密码错误");
        }
        return new StackUserDetails(user);
    }
}
