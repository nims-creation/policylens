package io.github.nimscreation.policylens.demo;

import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Component
@Profile("public-demo")
@RequiredArgsConstructor
public class PublicDemoFilter implements WebFilter {
    private final PublicDemoService demo;
    private static final Set<String> REVIEW = Set.of("/review/request-documents", "/review/final-decision",
            "/review/policy-answer", "/review/amount-explanation");

    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        var req = exchange.getRequest();
        String path = req.getURI().getRawPath();
        boolean get = req.getMethod().name().equals("GET");
        boolean post = req.getMethod().name().equals("POST");
        if (path.equals("/") || path.matches("/assets/[a-zA-Z0-9._-]+") || path.equals("/index.html")
                || path.equals("/vite.svg") || path.equals("/favicon.ico")) {
            return get ? chain.filter(exchange) : denied();
        }
        if (post && !"1".equals(req.getHeaders().getFirst("X-PolicyLens-Demo"))) return denied();
        if (post && path.equals("/api/demo/claim")) return chain.filter(exchange);
        return exchange.getSession().flatMap(session -> {
            String ref = session.getAttribute("claim");
            if (ref == null) return denied();
            if (get && path.equals("/api/policy-versions/" + session.getAttribute("policy") + "/pages/12")) {
                return chain.filter(exchange);
            }
            String prefix = "/api/claims/" + ref;
            if (!path.startsWith(prefix)) return denied();
            String tail = path.substring(prefix.length());
            boolean allowed = get && (tail.isEmpty() || tail.equals("/documents") || tail.equals("/review/history")
                    || tail.matches("/documents/[0-9]+/(content|text)") || tail.equals("/review/amount-comparison")
                    || tail.equals("/review/amount-explanation/stream"))
                    || post && (REVIEW.contains(tail) || tail.matches("/documents/[0-9]+/scan"));
            if (!allowed) return denied();
            if (tail.contains("amount-explanation") || tail.endsWith("/policy-answer") || tail.endsWith("/scan")) {
                return Mono.fromRunnable(demo::reserveAiRequest).subscribeOn(Schedulers.boundedElastic())
                        .then(Mono.defer(() -> chain.filter(exchange)));
            }
            return chain.filter(exchange);
        });
    }

    private Mono<Void> denied() {
        return Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
