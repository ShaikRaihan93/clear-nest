package com.household.planner

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service @Transactional
public class AuthService {
    private final UserRepository users
    private final PasswordEncoder encoder
    private final JdbcTemplate jdbc
    private final String setupToken
    public AuthService(UserRepository users,PasswordEncoder encoder,JdbcTemplate jdbc,@Value('${app.setup-token:}') String setupToken) {
        this.users=users; this.encoder=encoder; this.jdbc=jdbc; this.setupToken=setupToken
    }
    public boolean needsSetup() { return users.countByRole("ADMIN")==0; }
    public AppUser register(AuthController.Register input, boolean admin, String token) {
        jdbc.queryForObject("SELECT id FROM app_setup WHERE id=1 FOR UPDATE",Integer.class)
        if(admin) {
            if(!needsSetup())throw new ResponseStatusException(HttpStatus.CONFLICT,"An admin has already been set up. Please sign in.")
            if(setupToken.length()<32 || token==null || !MessageDigest.isEqual(setupToken.getBytes(StandardCharsets.UTF_8),token.getBytes(StandardCharsets.UTF_8)))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,"The setup key is incorrect or has not been configured.")
        } else if(needsSetup())throw new ResponseStatusException(HttpStatus.CONFLICT,"Complete the first admin setup before registering.")
        String email=normalize(input.email())
        if(users.findByEmail(email).isPresent())throw new ResponseStatusException(HttpStatus.CONFLICT,"An account with this email already exists. Please sign in.")
        if(input.password().getBytes(StandardCharsets.UTF_8).length>72)throw new IllegalArgumentException("Password must be at most 72 UTF-8 bytes.")
        AppUser user=new AppUser(); user.displayName=input.displayName().trim();user.email=email
        user.passwordHash=encoder.encode(input.password());user.role=admin?"ADMIN":"USER"
        users.saveAndFlush(user)
        if(admin)jdbc.update("UPDATE loans SET owner_id=? WHERE owner_id IS NULL",user.id)
        return user
    }
    public static String normalize(String email) { return email.trim().toLowerCase(Locale.ROOT); }
}
