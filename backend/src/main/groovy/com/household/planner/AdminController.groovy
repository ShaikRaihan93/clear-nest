package com.household.planner

import jakarta.validation.Valid
import jakarta.validation.constraints.*
import java.util.*
import org.springframework.web.bind.annotation.*
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Transactional
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

@RestController @RequestMapping("/api/admin") @Transactional
public class AdminController {
    private final UserRepository users
    private final CurrentUser current
    private final JdbcTemplate jdbc
    public AdminController(UserRepository users,CurrentUser current,JdbcTemplate jdbc){this.users=users;this.current=current;this.jdbc=jdbc;}
    @groovy.transform.TupleConstructor
    static class UserChange {
        @NotNull Boolean enabled
        @NotNull @Pattern(regexp="ADMIN|USER") String role
        Boolean enabled() { this.enabled }
        String role() { this.role }
    }
    @GetMapping("/dashboard") public Map<String,Object> dashboard(){
        def stats=jdbc.queryForMap("SELECT (SELECT COUNT(*) FROM app_users) AS users, (SELECT COUNT(*) FROM app_users WHERE enabled=TRUE) AS enabled_users, (SELECT COUNT(*) FROM app_users WHERE role='ADMIN') AS admins, (SELECT COUNT(*) FROM loans) AS loans, (SELECT COUNT(*) FROM payments) AS payments, COALESCE((SELECT SUM(principal) FROM loans),0)-COALESCE((SELECT SUM(principal_part) FROM payments),0) AS outstanding")
        def list=jdbc.queryForList("SELECT u.id,u.display_name,u.email,u.role,u.enabled,u.created_at,(SELECT COUNT(*) FROM loans l WHERE l.owner_id=u.id) AS loan_count FROM app_users u ORDER BY u.created_at DESC,u.id DESC")
        def audit=jdbc.queryForList("SELECT a.id,u.display_name AS actor,t.email AS target,a.description,a.created_at FROM admin_audit a JOIN app_users u ON u.id=a.actor_id JOIN app_users t ON t.id=a.target_id ORDER BY a.id DESC LIMIT 50")
        return Map.of("stats",stats,"users",list,"audit",audit)
    }
    @PatchMapping("/users/{id}") public AuthController.UserView change(@PathVariable Long id,@Valid @RequestBody UserChange input){
        jdbc.queryForObject("SELECT id FROM app_setup WHERE id=1 FOR UPDATE",Integer.class)
        def actor=current.get()
        if(actor.id.equals(id) && (!input.enabled() || !input.role().equals("ADMIN")))throw new IllegalArgumentException("You cannot disable or demote your own admin account.")
        def u=users.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"User not found."))
        if(u.role.equals("ADMIN") && (!input.enabled() || input.role().equals("USER")) && users.findAll().stream().filter(v->v.enabled&&v.role.equals("ADMIN")).count()<=1)
            throw new IllegalArgumentException("At least one active admin must remain.")
        String description="Role "+u.role+" → "+input.role()+"; account "+(input.enabled()?"enabled":"disabled")
        u.role=input.role();u.enabled=input.enabled();users.save(u)
        jdbc.update("INSERT INTO admin_audit(actor_id,target_id,description) VALUES (?,?,?)",actor.id,u.id,description)
        return AuthController.UserView.of(u)
    }
}
