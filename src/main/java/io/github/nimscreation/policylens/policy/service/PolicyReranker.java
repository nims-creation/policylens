package io.github.nimscreation.policylens.policy.service;

import io.github.nimscreation.policylens.policy.dto.PolicySearchHit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

final class PolicyReranker {
    private static final Set<String> STOP = Set.of("the", "for", "any", "are", "what", "who",
            "when", "and", "how", "with", "does", "this", "that", "can", "under", "policy");

    private PolicyReranker() {}

    static List<PolicySearchHit> rank(String question, List<PolicySearchHit> candidates) {
        var query = terms(question);
        return candidates.stream().sorted(Comparator.comparingDouble((PolicySearchHit hit) -> {
            var heading = terms(hit.heading());
            var body = terms(hit.text());
            double matches = query.stream().mapToDouble(term ->
                    heading.contains(term) ? 2 : body.contains(term) ? 1 : 0).sum();
            return hit.score() + 0.12 * matches / Math.max(1, query.size());
        }).reversed()).limit(3).toList();
    }

    private static Set<String> terms(String text) {
        if (text == null) return Set.of();
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(word -> word.length() > 2 && !STOP.contains(word)).collect(Collectors.toSet());
    }
}
