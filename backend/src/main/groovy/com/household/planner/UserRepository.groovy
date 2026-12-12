package com.household.planner
import java.util.Optional
import org.springframework.data.jpa.repository.JpaRepository
public interface UserRepository extends JpaRepository<AppUser,Long> {
    Optional<AppUser> findByEmail(String email)
    long countByRole(String role)
}
