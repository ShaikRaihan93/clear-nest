package com.household.planner

import org.springframework.stereotype.Component
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

@Component
public class CurrentUser {
    private final UserRepository users
    public CurrentUser(UserRepository users) { this.users=users; }
    public AppUser get() {
        def authentication=SecurityContextHolder.getContext().getAuthentication()
        if (authentication==null || !authentication.isAuthenticated()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Please sign in.")
        return users.findByEmail(authentication.getName()).filter(u->u.enabled)
            .orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Please sign in again."))
    }
    public Long id() { return get().id; }
}
