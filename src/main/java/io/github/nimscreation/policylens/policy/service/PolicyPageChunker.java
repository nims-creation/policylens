package io.github.nimscreation.policylens.policy.service;

import io.github.nimscreation.policylens.policy.dto.PolicyChunkResponse;
import io.github.nimscreation.policylens.policy.dto.PolicyPageResponse;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class PolicyPageChunker {

    private static final Pattern NUMBERED_SECTION =
            Pattern.compile("^\\d+(?:\\.\\d+)+\\.?\\s+\\S.*$");

    private static final Pattern ROMAN_TITLED_CLAUSE =
            Pattern.compile("^([ivxlcdm]+\\.\\s+[^:]+):", Pattern.CASE_INSENSITIVE);

    public List<PolicyChunkResponse> split(PolicyPageResponse page) {
        List<PolicyChunkResponse> chunks = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        String heading = null;

        for (String rawLine : page.text().lines().toList()) {
            String line = rawLine.strip();
            if (line.isEmpty()) {
                continue;
            }

            String nextHeading = headingOf(line);
            if (nextHeading != null) {
                addChunk(chunks, page, heading, body);
                body.setLength(0);
                heading = nextHeading;
            }

            if (!body.isEmpty()) {
                body.append(' ');
            }
            body.append(line);
        }

        addChunk(chunks, page, heading, body);
        return List.copyOf(chunks);
    }

    private String headingOf(String line) {
        if (NUMBERED_SECTION.matcher(line).matches()) {
            return line;
        }

        Matcher matcher = ROMAN_TITLED_CLAUSE.matcher(line);
        return matcher.find() ? matcher.group(1) : null;
    }

    private void addChunk(List<PolicyChunkResponse> chunks,
                          PolicyPageResponse page,
                          String heading,
                          StringBuilder body) {
        if (body.isEmpty()) {
            return;
        }

        chunks.add(new PolicyChunkResponse(
                page.policyVersionId(),
                page.versionReference(),
                page.pageNumber(),
                chunks.size() + 1,
                heading,
                body.toString()
        ));
    }
}