package io.github.nimscreation.policylens.auth.service;

import io.github.nimscreation.policylens.auth.dto.Credentials;
import io.github.nimscreation.policylens.auth.dto.Staff;
import io.github.nimscreation.policylens.auth.repository.StaffRepository;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("!public-demo & !prepare-demo")
public class StaffService implements ApplicationRunner {
    private final StaffRepository accounts;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);
    private final String dummy = encoder.encode(UUID.randomUUID().toString());
    private final Semaphore checks = new Semaphore(3);
    private final String bootstrap;

    public StaffService(StaffRepository accounts, @Value("${policylens.admin.password:}") String password) {
        this.accounts = accounts;
        bootstrap = password;
    }

    @Override public void run(ApplicationArguments args) {
        if (accounts.find("admin").isPresent()) return;
        if (bootstrap.isBlank()) {
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("No admin yet. Set POLICYLENS_ADMIN_PASSWORD and restart.");
            return;
        }
        if (!validPassword(bootstrap)) throw new IllegalStateException("Admin password requires 12+ characters and at most 72 UTF-8 bytes");
        accounts.insert("admin", encoder.encode(bootstrap), "ADMIN");
    }

    private boolean validPassword(String password) {
        return password != null && !password.isBlank() && password.codePointCount(0, password.length()) >= 12
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    private String username(Credentials input) {
        return input.username() == null ? "" : input.username().strip().toLowerCase(Locale.ROOT);
    }

    public Staff register(Credentials input) {
        String name = username(input);
        if (!name.matches("[a-z0-9][a-z0-9._@-]{2,63}") || name.equals("admin") || !validPassword(input.password()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid staff credentials");
        if (!accounts.insert(name, encoder.encode(input.password()), "REVIEWER"))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already registered");
        return new Staff(name, "REVIEWER");
    }

    public Staff login(Credentials input) {
        String name = username(input);
        if (!checks.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        try {
            if (validPassword(input.password()) && name.matches("[a-z0-9][a-z0-9._@-]{2,63}")) {
                var account = accounts.find(name);
                if (encoder.matches(input.password(), account.map(StaffRepository.Account::hash).orElse(dummy))
                        && account.isPresent()) return new Staff(name, account.get().role());
            }
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        } finally {
            checks.release();
        }
    }
}
