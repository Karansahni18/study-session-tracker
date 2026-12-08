package com.karan.studysessiontracker.security;

import com.karan.studysessiontracker.entity.AccountStatus;
import com.karan.studysessiontracker.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/** The authenticated user as Spring Security sees it. Wraps the entity loaded for this request. */
public class AppUserPrincipal implements UserDetails {

    private final User user;
    private final String sessionId;

    public AppUserPrincipal(User user) {
        this(user, null);
    }

    /** @param sessionId identifies the device this request came from; null outside a token-authenticated request */
    public AppUserPrincipal(User user, String sessionId) {
        this.user = user;
        this.sessionId = sessionId;
    }

    public String getSessionId() {
        return sessionId;
    }

    public User getUser() {
        return user;
    }

    public Long getId() {
        return user.getId();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
    }

    @Override
    public String getPassword() {
        return user.getPassword();
    }

    @Override
    public String getUsername() {
        return user.getUsername();
    }

    @Override
    public boolean isAccountNonLocked() {
        return !user.isLockedNow();
    }

    @Override
    public boolean isEnabled() {
        return user.getStatus() == AccountStatus.ACTIVE;
    }
}
