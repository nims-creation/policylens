package io.github.nimscreation.policylens.policy.repository;

import io.github.nimscreation.policylens.policy.dto.PolicyPageResponse;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PolicyJobRepository {
    private final JdbcTemplate db;

    public PolicyJobRepository(JdbcTemplate db) {
        this.db = db;
    }

    public record Work(UUID lease, PolicyPageResponse page, int offset, int totalPages, int failures) {}

    @Transactional
    public Optional<Work> take() {
        // No transaction stays open during an embedding or upsert request.
        if (db.queryForList("""
                SELECT singleton FROM policy_index_permit WHERE available_at <= now()
                FOR UPDATE SKIP LOCKED
                """, Boolean.class).isEmpty()) return Optional.empty();
        UUID lease = UUID.randomUUID();
        var work = db.query("""
                SELECT j.policy_id, p.version_reference, j.completed_pages+1 AS page,
                       s.pages[j.completed_pages+1] AS body, cardinality(s.pages) AS total,
                       j.batch_offset, j.failures
                FROM policy_index_jobs j JOIN policy_sources s ON s.policy_id=j.policy_id
                JOIN policy_versions p ON p.id=j.policy_id
                WHERE j.state IN ('QUEUED','RUNNING','RETRY_WAIT') AND j.next_attempt<=now()
                ORDER BY j.next_attempt,j.policy_id LIMIT 1 FOR UPDATE OF j SKIP LOCKED
                """, (rs, row) -> new Work(lease, new PolicyPageResponse(rs.getLong("policy_id"),
                rs.getString("version_reference"), rs.getInt("page"), rs.getString("body")),
                rs.getInt("batch_offset"), rs.getInt("total"), rs.getInt("failures"))).stream().findFirst();
        if (work.isPresent()) {
            db.update("UPDATE policy_index_permit SET lease=?, available_at=now()+interval '2 minutes'", lease);
            db.update("""
                    UPDATE policy_index_jobs SET state='RUNNING',lease=?,next_attempt=now()+interval '2 minutes'
                    WHERE policy_id=?
                    """, lease, work.get().page().policyVersionId());
        }
        return work;
    }

    private boolean release(Work job, long seconds) {
        return db.update("""
                UPDATE policy_index_permit SET lease=NULL,available_at=now()+? * interval '1 second' WHERE lease=?
                """, seconds, job.lease()) == 1;
    }

    @Transactional
    public void advance(Work job, int count, boolean endOfPage, long delay) {
        if (!release(job, delay)) return;
        boolean done = endOfPage && job.page().pageNumber() == job.totalPages();
        db.update("""
                UPDATE policy_index_jobs SET state=?,completed_pages=completed_pages+?,
                  skipped_pages=skipped_pages+?, indexed_chunks=indexed_chunks+?,batch_offset=?,
                  failures=0, last_error=NULL, lease=NULL,next_attempt=now()
                WHERE policy_id=? AND lease=?
                """, done ? "READY" : "QUEUED", endOfPage ? 1 : 0, count == 0 ? 1 : 0, count,
                endOfPage ? 0 : job.offset() + count, job.page().policyVersionId(), job.lease());
    }

    @Transactional
    public void fail(Work job, String reason, boolean retry, long wait, long cooldown) {
        if (!release(job, cooldown)) return;
        db.update("""
                UPDATE policy_index_jobs SET state=?, failures=failures+1, last_error=?, lease=NULL,
                    next_attempt=now()+? * interval '1 second'
                WHERE policy_id=? AND lease=?
                """, retry ? "RETRY_WAIT" : "FAILED", reason, wait, job.page().policyVersionId(), job.lease());
    }
}
