package com.household.planner

import jakarta.servlet.http.*
import jakarta.validation.Valid
import jakarta.validation.constraints.*
import java.time.Instant
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import org.springframework.web.bind.annotation.*
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.AuthorityUtils
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.csrf.*
import org.springframework.web.server.ResponseStatusException

@RestController @RequestMapping("/api/auth")
public class AuthController {
    @groovy.transform.TupleConstructor
    static class Register {
        @NotBlank @Size(max=100) String displayName
        @NotBlank @Email @Size(max=254) String email
        @NotNull @Size(min=10,max=72) String password
        String displayName() { this.displayName }
        String email() { this.email }
        String password() { this.password }
    }
    @groovy.transform.TupleConstructor
    static class Setup {
        @NotBlank @Size(max=200) String setupToken
        @NotBlank @Size(max=100) String displayName
        @NotBlank @Email @Size(max=254) String email
        @NotNull @Size(min=10,max=72) String password
        String setupToken() { this.setupToken }
        String displayName() { this.displayName }
        String email() { this.email }
        String password() { this.password }
    }
    @groovy.transform.TupleConstructor
    static class Login {
        @NotBlank @Email @Size(max=254) String email
        @NotNull @Size(max=200) String password
        String email() { this.email }
        String password() { this.password }
    }
    public static record UserView(Long id,String displayName,String email,String role) { static UserView of(AppUser u){return new UserView(u.id,u.displayName,u.email,u.role);} }
    private final AuthService service
    private final UserRepository users
    private final PasswordEncoder encoder
    private final CurrentUser current
    private final HttpSessionSecurityContextRepository contexts
    private final CsrfTokenRepository csrf
    private final String dummyHash
    private static record Attempt(int failures,long expires) {}
    private final ConcurrentHashMap<String,Attempt> attempts=new ConcurrentHashMap<>()
    public AuthController(AuthService service,UserRepository users,PasswordEncoder encoder,CurrentUser current,HttpSessionSecurityContextRepository contexts,CsrfTokenRepository csrf) {
        this.service=service;this.users=users;this.encoder=encoder;this.current=current;this.contexts=contexts;this.csrf=csrf
        dummyHash=encoder.encode(UUID.randomUUID().toString())
    }
    @GetMapping("/csrf") public Map<String,String> csrf(CsrfToken token) { return Map.of("token",token.getToken(),"headerName",token.getHeaderName()); }
    @GetMapping("/status") public Map<String,Boolean> status() { return Map.of("setupRequired",service.needsSetup()); }
    @GetMapping("/me") public UserView me() { return UserView.of(current.get()); }
    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED)
    public UserView register(@Valid @RequestBody Register input,HttpServletRequest req,HttpServletResponse res) {
        checkThrottle(req);return signIn(service.register(input,false,null),req,res)
    }
    @PostMapping("/setup") @ResponseStatus(HttpStatus.CREATED)
    public UserView setup(@Valid @RequestBody Setup input,HttpServletRequest req,HttpServletResponse res) {
        checkThrottle(req)
        try { return signIn(service.register(new Register(input.displayName(),input.email(),input.password()),true,input.setupToken()),req,res); }
        catch(ResponseStatusException ex){fail(req);throw ex;}
    }
    @PostMapping("/login") public UserView login(@Valid @RequestBody Login input,HttpServletRequest req,HttpServletResponse res) {
        checkThrottle(req)
        def user=users.findByEmail(AuthService.normalize(input.email()))
        boolean matches=encoder.matches(input.password(),user.map(u->u.passwordHash).orElse(dummyHash))
        if(user.isEmpty() || !matches || !user.get().enabled) {fail(req);throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Email or password is incorrect, or the account is disabled.");}
        return signIn(user.get(),req,res)
    }
    private UserView signIn(AppUser u,HttpServletRequest req,HttpServletResponse res) {
        if(req.getSession(false)!=null)req.changeSessionId(); else req.getSession(true)
        def context=SecurityContextHolder.createEmptyContext()
        context.setAuthentication(new UsernamePasswordAuthenticationToken(u.email,null,AuthorityUtils.createAuthorityList("ROLE_"+u.role)))
        SecurityContextHolder.setContext(context);contexts.saveContext(context,req,res);csrf.saveToken(null,req,res)
        attempts.remove(req.getRemoteAddr());return UserView.of(u)
    }
    private void checkThrottle(HttpServletRequest req) {
        long now=Instant.now().toEpochMilli();attempts.entrySet().removeIf(e->e.getValue().expires<now)
        def attempt=attempts.get(req.getRemoteAddr())
        if(attempt!=null && attempt.failures>=10)throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Too many attempts. Please wait 15 minutes.")
    }
    private void fail(HttpServletRequest req) { if(attempts.size()<10000)attempts.compute(req.getRemoteAddr(),(key,a)->new Attempt(a==null?1:a.failures+1,Instant.now().plusSeconds(900).toEpochMilli())); }
}
