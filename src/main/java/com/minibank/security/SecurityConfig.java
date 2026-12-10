package com.minibank.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * The security rules for every HTTP request.
 *
 * <p>Spring Security is a chain of filters that runs BEFORE any controller. For a
 * request with "Authorization: Bearer xyz", the resource-server filter verifies the
 * token with our JwtDecoder; if it is valid, the user and their role are stored for
 * this request. Then the rules below decide: allowed, 401 (who are you?) or 403
 * (you may not do this).
 */
@Configuration
@EnableMethodSecurity // enables @PreAuthorize on controllers and services
public class SecurityConfig {

    private static final String[] PUBLIC_ENDPOINTS = {
            "/api/v1/auth/**",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/actuator/health",       // liveness for Docker/CI; reveals only UP or DOWN
            "/error"
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtAuthenticationConverter jwtAuthenticationConverter,
                                                   JsonSecurityErrorHandler securityErrorHandler) throws Exception {
        http
                // CSRF protects browser cookie sessions. We use no cookies, only bearer
                // tokens sent explicitly by the client, so CSRF protection is not needed.
                .csrf(AbstractHttpConfigurer::disable)
                // Stateless: the server keeps no login session; every request carries its token.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())   // deny by default
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                        .authenticationEntryPoint(securityErrorHandler)
                        .accessDeniedHandler(securityErrorHandler))
                // Same JSON 401/403 bodies when no token was sent at all.
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(securityErrorHandler)
                        .accessDeniedHandler(securityErrorHandler));
        return http.build();
    }

    /**
     * BCrypt with cost 12: each hash takes roughly 0.2-0.3 s on purpose, which makes
     * guessing passwords from a stolen database extremely slow. Every hash also gets
     * a random salt, so two users with the same password get different hashes.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
