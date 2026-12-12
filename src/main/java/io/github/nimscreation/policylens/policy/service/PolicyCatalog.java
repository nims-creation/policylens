package io.github.nimscreation.policylens.policy.service;

import io.github.nimscreation.policylens.policy.dto.PolicySummary;
import io.github.nimscreation.policylens.policy.repository.PolicyCatalogRepository;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PolicyCatalog {
    private final PolicyCatalogRepository repository;

    public PolicyCatalog(PolicyCatalogRepository repository) {
        this.repository = repository;
    }

    public List<PolicySummary> list() {
        return repository.list(null);
    }

    public PolicySummary get(long id) {
        return repository.list(id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown edition"));
    }

    private static String field(String value) {
        String text = value.strip().replaceAll("\\s+", " ");
        if (text.isEmpty() || text.length() > 255 || text.indexOf(0) >= 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid edition metadata");
        return text;
    }

    // This exact Star edition stores columns in reading order. Sorting by Y mixes them.
    static boolean sortByPosition(String sha256) {
        return !"b1dbe8fb78646f75566d47c32b7ebfa27c4071941c8f548224c461ee35a8021f".equals(sha256);
    }

    private static String[] read(byte[] bytes, String digest) {
        if (bytes.length == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empty PDF");
        if (bytes.length > 10485760)
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Expected PDF up to 10 MiB");
        try (var pdf = Loader.loadPDF(bytes)) {
            int count = pdf.getNumberOfPages();
            if (pdf.isEncrypted() || count < 1 || count > 500)
                throw new IOException("Unsupported PDF");
            String[] pages = new String[count];
            var stripper = new PDFTextStripper();
            stripper.setSortByPosition(sortByPosition(digest));
            long chars = 0;
            for (int i = 0; i < count; i++) {
                stripper.setStartPage(i + 1);
                stripper.setEndPage(i + 1);
                pages[i] = stripper.getText(pdf).replace("\u0000", "").strip();
                chars += pages[i].length();
                if (chars > 5000000) throw new IOException("Too much text");
            }
            if (chars == 0) throw new IOException("Missing text layer");
            return pages;
        } catch (IOException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Supply a readable, unlocked text PDF with 1 to 500 pages", e);
        }
    }

    @Transactional
    public PolicySummary upload(String insurerName, String productName, String versionReference, byte[] pdf)
            throws java.security.NoSuchAlgorithmException {
        String insurer = field(insurerName);
        String product = field(productName);
        String version = field(versionReference);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(pdf));
        String[] pages = read(pdf, digest);
        Long id = repository.insert(insurer, product, version, digest);
        if (id == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Duplicate edition");
        try {
            repository.queue(id, digest, pdf, pages);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "PDF already imported", e);
        }
        return get(id);
    }

    @Transactional
    public PolicySummary indexExisting(long id) throws java.security.NoSuchAlgorithmException {
        get(id);
        String key = repository.lockAndReadKey(id);
        if (!get(id).state().equals("EXTERNAL"))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Edition already has an index job");
        try {
            byte[] pdf = PolicyPageService.readSource(key);
            String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(pdf));
            repository.queue(id, digest, pdf, read(pdf, digest));
            repository.setActive(id, false);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Check local policy wording", ex);
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "PDF already imported", ex);
        }
        return get(id);
    }

    @Transactional
    public PolicySummary retry(long id) {
        get(id);
        if (repository.retry(id) == 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only failed jobs can retry");
        return get(id);
    }

    @Transactional
    public PolicySummary activate(long id, boolean active) {
        get(id);
        repository.lockAndReadKey(id);
        int updated = repository.setActive(id, active);
        if (updated == 0) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Only ready imports can activate");
        return get(id);
    }
}
