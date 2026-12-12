package io.github.nimscreation.policylens.policy.repository;

import io.github.nimscreation.policylens.policy.dto.PolicySummary;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PolicyCatalogRepository {
    private final JdbcTemplate db;

    public PolicyCatalogRepository(JdbcTemplate db) {
        this.db = db;
    }

    public List<PolicySummary> list(Long id) {
        return db.query("""
                SELECT p.*, cardinality(s.pages) AS total, coalesce(j.state,'EXTERNAL') AS state,
                   j.completed_pages,j.skipped_pages,j.indexed_chunks,j.failures,j.last_error,
                   CASE WHEN j.state IN ('QUEUED','RETRY_WAIT') THEN j.next_attempt END AS due
                FROM policy_versions p LEFT JOIN policy_sources s ON s.policy_id=p.id
                LEFT JOIN policy_index_jobs j ON j.policy_id=p.id
                WHERE (?::bigint IS NULL OR p.id=?) ORDER BY p.id
                """, (rs, row) -> new PolicySummary(rs.getLong("id"), rs.getString("insurer_name"),
                rs.getString("product_name"), rs.getString("version_reference"), rs.getBoolean("active"),
                rs.getString("state"), rs.getObject("total", Integer.class), rs.getInt("completed_pages"),
                rs.getInt("skipped_pages"), rs.getInt("indexed_chunks"), rs.getInt("failures"),
                rs.getTimestamp("due") == null ? null : rs.getTimestamp("due").toInstant(),
                rs.getString("last_error")), id, id);
    }

    public Long insert(String insurer, String product, String version, String digest) {
        // Serialize the case-insensitive duplicate check without rewriting existing edition names.
        db.execute("LOCK TABLE policy_versions IN SHARE ROW EXCLUSIVE MODE");
        return db.query("""
                INSERT INTO policy_versions(insurer_name,product_name,version_reference,document_key,active)
                SELECT ?,?,?,?,false WHERE NOT EXISTS (
                    SELECT 1 FROM policy_versions WHERE lower(trim(insurer_name))=lower(?)
                    AND lower(trim(product_name))=lower(?) AND lower(trim(version_reference))=lower(?))
                ON CONFLICT DO NOTHING RETURNING id
                """, (rs, row) -> rs.getLong(1), insurer, product, version, "sha256:" + digest,
                insurer, product, version).stream().findFirst().orElse(null);
    }

    public String lockAndReadKey(long id) {
        return db.queryForObject("SELECT document_key FROM policy_versions WHERE id=? FOR UPDATE", String.class, id);
    }

    public void queue(long id, String digest, byte[] pdf, String[] pages) {
        db.update("INSERT INTO policy_sources(policy_id,sha256,pdf,pages) VALUES (?,?,?,?)", ps -> {
            ps.setLong(1, id);
            ps.setString(2, digest);
            ps.setBytes(3, pdf);
            ps.setArray(4, ps.getConnection().createArrayOf("text", pages));
        });
        db.update("INSERT INTO policy_index_jobs(policy_id) VALUES (?)", id);
    }

    public int setActive(long id, boolean active) {
        return db.update("""
                UPDATE policy_versions SET active=? WHERE id=? AND
                (NOT ? OR NOT EXISTS (SELECT 1 FROM policy_index_jobs WHERE policy_id=? AND state <> 'READY'))
                """, active, id, active, id);
    }

    public int retry(long id) {
        return db.update("""
                UPDATE policy_index_jobs SET state='QUEUED',failures=0,next_attempt=now(),last_error=NULL
                WHERE policy_id=? AND state='FAILED'
                """, id);
    }
}
