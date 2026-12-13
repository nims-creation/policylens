package io.github.nimscreation.policylens.auth.repository;

import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("!public-demo")
public class StaffRepository {
    private final JdbcTemplate jdbc;

    public StaffRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record Account(String hash, String role) {}

    public Optional<Account> find(String username) {
        return jdbc.query("SELECT password_hash, role FROM staff_accounts WHERE username = ?",
                (rs, i) -> new Account(rs.getString(1), rs.getString(2)), username).stream().findFirst();
    }

    public boolean insert(String username, String hash, String role) {
        return jdbc.update("""
                INSERT INTO staff_accounts(username, password_hash, role) VALUES (?, ?, ?)
                ON CONFLICT (username) DO NOTHING
                """, username, hash, role) == 1;
    }
}
