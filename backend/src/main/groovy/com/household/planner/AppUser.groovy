package com.household.planner

import jakarta.persistence.*
import java.time.Instant
import com.fasterxml.jackson.annotation.JsonIgnore

@Entity @Table(name="app_users")
public class AppUser {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id
    public String displayName
    public String email
    @JsonIgnore public String passwordHash
    public String role
    public boolean enabled = true
    public Instant createdAt = Instant.now()
    protected AppUser() {}
}
