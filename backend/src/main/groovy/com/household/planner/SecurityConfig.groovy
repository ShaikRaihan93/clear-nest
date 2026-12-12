package com.household.planner

import java.io.IOException
import jakarta.servlet.*
import jakarta.servlet.http.*
import org.springframework.context.annotation.*
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.AuthorityUtils
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.context.SecurityContextHolderFilter
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository
import org.springframework.security.web.csrf.CsrfTokenRepository
import org.springframework.web.filter.OncePerRequestFilter

@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }
    @Bean HttpSessionSecurityContextRepository contextRepository() { return new HttpSessionSecurityContextRepository(); }
    @Bean CsrfTokenRepository csrfRepository() { return new HttpSessionCsrfTokenRepository(); }
    @Bean SecurityFilterChain security(HttpSecurity http, UserRepository users,
            HttpSessionSecurityContextRepository contexts, CsrfTokenRepository csrf) throws Exception {
        http.csrf(c->c.csrfTokenRepository(csrf))
            .securityContext(c->c.securityContextRepository(contexts))
            .sessionManagement(c->c.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
            .requestCache(c->c.disable()).formLogin(c->c.disable()).httpBasic(c->c.disable())
            .authorizeHttpRequests(a->a
                .requestMatchers("/api/auth/csrf","/api/auth/status","/api/auth/login","/api/auth/register","/api/auth/setup","/actuator/health").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll())
            .exceptionHandling(e->e
                .authenticationEntryPoint((req,res,ex)->SecurityConfig.jsonError(res,401,"Please sign in to continue."))
                .accessDeniedHandler((req,res,ex)->SecurityConfig.jsonError(res,403,"Access denied or your security token expired. Refresh and try again.")))
            .logout(l->l.logoutUrl("/api/auth/logout").invalidateHttpSession(true).deleteCookies("JSESSIONID")
                .logoutSuccessHandler((req,res,auth)->res.setStatus(204)))
            .addFilterAfter(new OncePerRequestFilter() {
                @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws ServletException,IOException {
                    def auth=SecurityContextHolder.getContext().getAuthentication()
                    if (auth!=null && auth.isAuthenticated()) {
                        def user=users.findByEmail(auth.getName()).filter(u->u.enabled)
                        if(user.isEmpty()) {
                            SecurityContextHolder.clearContext()
                            if(req.getSession(false)!=null)req.getSession(false).invalidate()
                        } else {
                            def u=user.get()
                            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(u.email,null,AuthorityUtils.createAuthorityList("ROLE_"+u.role)))
                        }
                    }
                    chain.doFilter(req,res)
                }
            }, SecurityContextHolderFilter.class)
        return http.build()
    }
    static void jsonError(HttpServletResponse res,int status,String message) throws IOException {
        res.setStatus(status); res.setContentType("application/json"); res.getWriter().write("{\"message\":\""+message+"\"}")
    }
}
