package io.github.nimscreation.policylens.auth.config;

import io.github.nimscreation.policylens.auth.service.StaffSessions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.authentication.HttpStatusServerEntryPoint;

@Configuration(proxyBeanMethods = false)
public class AccessRules {
    private ServerHttpSecurity base(ServerHttpSecurity http) {
        return http.httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .requestCache(ServerHttpSecurity.RequestCacheSpec::disable);
    }

    @Bean
    @Profile("!public-demo")
    SecurityWebFilterChain privateApi(ServerHttpSecurity http, StaffSessions sessions) {
        return base(http).securityContextRepository(sessions)
                .exceptionHandling(errors -> errors.authenticationEntryPoint(
                        new HttpStatusServerEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeExchange(routes -> routes
                        .pathMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/favicon.ico",
                                "/vite.svg", "/api/auth/csrf").permitAll()
                        .pathMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .pathMatchers(HttpMethod.POST, "/api/auth/register", "/api/policy-versions",
                                "/api/policy-versions/{id}/index", "/api/policy-versions/{id}/retry",
                                "/api/policy-versions/{id}/pages/{page}/index").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.PUT, "/api/policy-versions/{id}/active").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/auth/me", "/api/policy-versions/**").hasAnyRole("ADMIN", "REVIEWER")
                        .pathMatchers(HttpMethod.POST, "/api/auth/logout", "/api/policy-versions/{id}/search",
                                "/api/policy-versions/{id}/answer").hasAnyRole("ADMIN", "REVIEWER")
                        .pathMatchers("/api/claims/**", "/api/review-batches/**").hasAnyRole("ADMIN", "REVIEWER")
                        .anyExchange().denyAll()).build();
    }

    @Bean
    @Profile("public-demo")
    SecurityWebFilterChain demoApi(ServerHttpSecurity http) {
        // PublicDemoFilter enforces the synthetic-session allowlist and custom POST header.
        return base(http).csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(routes -> routes.anyExchange().permitAll()).build();
    }
}
