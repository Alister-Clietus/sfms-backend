package com.sfms.iam.security;


import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.sfms.iam.entity.RoleStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;
import java.util.Map;

@Getter
@Builder
@AllArgsConstructor
public class UserPrincipal implements UserDetails, OAuth2User {

    private final UUID id;
    private final String email;
    private final RoleStatus status;
    private final Collection<? extends GrantedAuthority> authorities;
    private transient Map<String, Object> attributes;

    public static UserPrincipal create(UUID id, String email, RoleStatus status, List<String> roles) {
        List<GrantedAuthority> authorities = roles.stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .toList();

        return UserPrincipal.builder()
                .id(id)
                .email(email)
                .status(status)
                .authorities(authorities)
                .build();
    }

    public static UserPrincipal create(UUID id, String email, RoleStatus status, List<String> roles, Map<String, Object> attributes) {
        UserPrincipal userPrincipal = create(id, email, status, roles);
        userPrincipal.attributes = attributes;
        return userPrincipal;
    }

    @Override
    public String getPassword() {
        return null; // OAuth2 users do not have passwords stored in our DB
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return status != RoleStatus.SUSPENDED;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public Map<String, Object> getAttributes() {
        return attributes;
    }

    @Override
    public String getName() {
        return String.valueOf(id);
    }
}