package io.github.nimscreation.policylens.batch;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.nimscreation.policylens.claim.service.ClaimAmountComparisonService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class ComparisonBatchService {
    public record Item(String claimReference, long billDocumentId, long formDocumentId) {}
    private final JdbcTemplate db;
    private final ObjectMapper mapper;
    private final ClaimAmountComparisonService comparison;

    @Transactional
    public void submit(UUID id, List<Item> items) throws Exception {
        if (items.isEmpty() || items.size() > 1000 || items.stream().anyMatch(item -> item == null ||
                item.claimReference() == null || item.claimReference().isBlank() || item.claimReference().length() > 128 ||
                item.billDocumentId() < 1 || item.formDocumentId() < 1 || item.formDocumentId() == item.billDocumentId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Supply 1–1000 valid comparisons");
        }
        String json = mapper.writeValueAsString(items);
        int added = db.update("INSERT INTO comparison_batches VALUES (?, ?::jsonb) ON CONFLICT DO NOTHING", id, json);
        if (added == 0) {
            if (!Boolean.TRUE.equals(db.queryForObject("SELECT input = ?::jsonb FROM comparison_batches WHERE id = ?",
                    Boolean.class, json, id))) throw new ResponseStatusException(HttpStatus.CONFLICT, "Batch ID already used");
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            var item = items.get(i);
            db.update("INSERT INTO comparison_jobs(batch_id, position, claim_reference, bill_id, form_id) VALUES (?,?,?,?,?)",
                    id, i + 1, item.claimReference(), item.billDocumentId(), item.formDocumentId());
        }
    }

    public List<Map<String,Object>> results(UUID id) {
        var rows = db.queryForList("SELECT position, claim_reference, coalesce(outcome,'PENDING') AS outcome, difference " +
                "FROM comparison_jobs WHERE batch_id=? ORDER BY position", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return rows;
    }

    @Transactional
    public boolean processOne() {
        var pending = db.query("SELECT batch_id, position, claim_reference, bill_id, form_id FROM comparison_jobs " +
                "WHERE outcome IS NULL ORDER BY batch_id, position LIMIT 1 FOR UPDATE SKIP LOCKED",
                (r,n) -> new Job(r.getObject(1,UUID.class),r.getInt(2),r.getString(3),r.getLong(4),r.getLong(5)));
        if (pending.isEmpty()) return false;
        var job = pending.getFirst();
        String outcome;
        java.math.BigDecimal difference = null;
        try {
            var result = comparison.compare(job.reference(),job.bill(),job.form());
            outcome = result.map(value -> value.status().name()).orElse("NOT_FOUND");
            if (result.isPresent()) difference = result.get().difference();
        } catch (java.io.IOException e) {
            outcome = "READ_ERROR";
        } catch (Exception e) {
            if (e instanceof RuntimeException runtime) throw runtime;
            outcome = "READ_ERROR";
        }
        db.update("UPDATE comparison_jobs SET outcome=?, difference=? WHERE batch_id=? AND position=?",
                outcome, difference, job.batch(), job.position());
        return true;
    }
    private record Job(UUID batch, int position, String reference, long bill, long form) {}
}
