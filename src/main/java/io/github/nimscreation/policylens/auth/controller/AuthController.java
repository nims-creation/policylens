package io.github.nimscreation.policylens.auth.controller;

import io.github.nimscreation.policylens.auth.dto.Credentials;
import io.github.nimscreation.policylens.auth.dto.Staff;
import io.github.nimscreation.policylens.auth.service.StaffService;
import io.github.nimscreation.policylens.auth.service.StaffSessions;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.server.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@Profile("!public-demo & !prepare-demo")
@RequestMapping("/api/auth")
public class AuthController {
    private final StaffService accounts;
    private final StaffSessions sessions;

    public AuthController(StaffService accounts, StaffSessions sessions) {
        this.accounts = accounts;
        this.sessions = sessions;
    }

    @GetMapping("/csrf")
    public Mono<Map<String, String>> csrf(ServerWebExchange exchange) {
        Mono<CsrfToken> token = exchange.getRequiredAttribute(CsrfToken.class.getName());
        return token.map(t -> Map.of("token", t.getToken()));
    }

    @PostMapping("/login")
    public Mono<Staff> login(@RequestBody Credentials input, ServerWebExchange exchange) {
        return Mono.fromCallable(() -> accounts.login(input)).subscribeOn(Schedulers.boundedElastic())
                .flatMap(staff -> sessions.start(exchange, staff));
    }

    @GetMapping("/me")
    public Staff me(Authentication auth) {
        return new Staff(auth.getName(), auth.getAuthorities().iterator().next().getAuthority().substring(5));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<Staff> register(@RequestBody Credentials input) {
        return Mono.fromCallable(() -> accounts.register(input)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> logout(ServerWebExchange exchange) {
        return sessions.end(exchange);
    }
}
