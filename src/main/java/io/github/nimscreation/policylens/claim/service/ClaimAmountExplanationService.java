package io.github.nimscreation.policylens.claim.service;

import io.github.nimscreation.policylens.claim.dto.AmountComparisonResponse;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
public class ClaimAmountExplanationService {

    private final ChatClient chatClient;

    public ClaimAmountExplanationService(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    public String explain(AmountComparisonResponse comparison) {
        if (comparison.status() == AmountComparisonResponse.Status.NEEDS_REVIEW) {
            return "Manual review required. At least one document amount could not be read.";
        }

        String explanation = prompt(comparison).call().content();
        if (explanation == null || explanation.isBlank()) {
            throw new IllegalStateException("Gemini returned an empty explanation");
        }
        return explanation.strip();
    }

    public Flux<String> stream(AmountComparisonResponse comparison) {
        if (comparison.status() == AmountComparisonResponse.Status.NEEDS_REVIEW) {
            return Flux.just(explain(comparison));
        }
        return prompt(comparison).stream().content().filter(part -> !part.isEmpty())
                .switchIfEmpty(Flux.error(new IllegalStateException("Empty explanation")));
    }

    private ChatClient.ChatClientRequestSpec prompt(AmountComparisonResponse comparison) {
        var bill = comparison.billTotal();
        var form = comparison.claimedAmount();

        String evidence = """
                Comparison status: %s
                Hospital bill: INR %s (document %d, page %d)
                Claim form: INR %s (document %d, page %d)
                Signed difference (claim form minus hospital bill): INR %s
                """.formatted(
                comparison.status(),
                bill.value().toPlainString(), bill.documentId(), bill.pageNumber(),
                form.value().toPlainString(), form.documentId(), form.pageNumber(),
                comparison.difference().toPlainString()
        );

        return chatClient.prompt()
                .system("""
                        Explain the supplied comparison to a hospital claim reviewer in plain English.
                        Use at most three sentences. Cite the document ID and page for each amount.
                        Use the supplied difference and say which amount is higher, or that they match.
                        Only report what the evidence shows. Do not infer fraud, coverage, or a cause
                        for a discrepancy. Leave approval decisions to the reviewer.
                        """)
                .user(evidence);
    }
}
