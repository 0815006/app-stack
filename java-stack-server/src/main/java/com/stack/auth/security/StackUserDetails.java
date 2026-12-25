package com.stack.auth.security;

import com.stack.auth.entity.StackUserEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * 保存在服务端会话中的认证主体。
 */
public final class StackUserDetails implements UserDetails {

    private final String userId;
    private final String empNo;
    private final String name;
    private final String passwordHash;
    private final int passwordVersion;
    private final boolean active;

    public StackUserDetails(StackUserEntity user) {
        this.userId = user.getId();
        this.empNo = user.getEmpNo();
        this.name = user.getName();
        this.passwordHash = user.getPasswordHash();
        this.passwordVersion = user.getPasswordVersion() == null ? 1 : user.getPasswordVersion();
        this.active = "ACTIVE".equals(user.getStatus());
    }

    public String getUserId() {
        return userId;
    }

    public String getEmpNo() {
        return empNo;
    }

    public String getName() {
        return name;
    }

    public int getPasswordVersion() {
        return passwordVersion;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_USER"));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return empNo;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}
