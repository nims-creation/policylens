package io.github.nimscreation.policylens.auth.service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import io.github.nimscreation.policylens.auth.dto.Staff;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.server.context.ServerSecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebSession;
import reactor.core.publisher.Mono;

@Service
@Profile("!public-demo")
public class StaffSessions implements ServerSecurityContextRepository {
    private static final String COOKIE = "PL_ACCESS";
    private static final String ID = "staff.token";
    private static final Duration TTL = Duration.ofMinutes(30);
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;

    public StaffSessions() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        var key = new SecretKeySpec(bytes, "HmacSHA256");
        encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        var verifier = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        verifier.setJwtValidator(JwtValidators.createDefaultWithIssuer("policylens"));
        decoder = verifier;
    }

    public Mono<Staff> start(ServerWebExchange exchange, Staff staff) {
        return exchange.getSession().flatMap(session -> session.changeSessionId().then(Mono.fromSupplier(() -> {
            String id = UUID.randomUUID().toString();
            Instant now = Instant.now();
            var claims = JwtClaimsSet.builder().issuer("policylens").subject(staff.username()).id(id)
                    .issuedAt(now).expiresAt(now.plus(TTL)).claim("role", staff.role()).build();
            var header = JwsHeader.with(MacAlgorithm.HS256).build();
            String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
            session.getAttributes().put(ID, id);
            cookie(exchange, token, TTL);
            return staff;
        })));
    }

    private void cookie(ServerWebExchange exchange, String value, Duration age) {
        boolean secure = "https".equalsIgnoreCase(exchange.getRequest().getURI().getScheme());
        exchange.getResponse().addCookie(ResponseCookie.from(COOKIE, value).httpOnly(true)
                .secure(secure).sameSite("Strict").path("/api").maxAge(age).build());
    }

    public Mono<Void> end(ServerWebExchange exchange) {
        cookie(exchange, "", Duration.ZERO);
        return exchange.getSession().flatMap(WebSession::invalidate);
    }

    @Override public Mono<SecurityContext> load(ServerWebExchange exchange) {
        var cookie = exchange.getRequest().getCookies().getFirst(COOKIE);
        if (cookie == null) return Mono.empty();
        return exchange.getSession().flatMap(session -> {
            String id = session.getAttribute(ID);
            if (id == null) return Mono.empty();
            try {
                Jwt jwt = decoder.decode(cookie.getValue());
                if (!id.equals(jwt.getId()) || jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now()))
                    return Mono.empty();
                var auth = UsernamePasswordAuthenticationToken.authenticated(jwt.getSubject(), null,
                        AuthorityUtils.createAuthorityList("ROLE_" + jwt.getClaimAsString("role")));
                return Mono.just(new SecurityContextImpl(auth));
            } catch (JwtException invalid) {
                return Mono.empty();
            }
        });
    }

    @Override public Mono<Void> save(ServerWebExchange exchange, SecurityContext context) {
        return Mono.error(new UnsupportedOperationException("Use explicit staff login"));
    }
}
