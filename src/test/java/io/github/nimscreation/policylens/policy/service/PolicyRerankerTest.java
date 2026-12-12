package io.github.nimscreation.policylens.policy.service;

import io.github.nimscreation.policylens.policy.dto.PolicySearchHit;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PolicyRerankerTest {
    private PolicySearchHit hit(int chunk, double score, String heading) {
        return new PolicySearchHit(score, 3, "demo", 12, chunk, heading, "Evidence");
    }

    @Test
    void relevantHeadingCanPromoteFourthCandidateWithoutChangingCosineScore() {
        var target = hit(4, 0.70, "Home Health Care");
        var hits = List.of(hit(1,.80,"Hospital"), hit(2,.79,"Room"), hit(3,.78,"Surgery"),target);
        var ranked = PolicyReranker.rank("What is home health care?", hits);
        assertEquals(3, ranked.size());
        assertEquals(target, ranked.getFirst());
        assertEquals(hits.subList(0,3), PolicyReranker.rank("unrelated", hits));
    }
}
