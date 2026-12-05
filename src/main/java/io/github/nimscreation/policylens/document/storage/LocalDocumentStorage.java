package io.github.nimscreation.policylens.document.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

@Component
public class LocalDocumentStorage {

    private final Path rootDirectory;
    private final long maxFileBytes;

    public LocalDocumentStorage(
            @Value("${policylens.storage.root:${user.home}/policylens-data/documents}")
            String rootDirectory,
            @Value("${policylens.storage.max-file-bytes:10485760}")
            long maxFileBytes) {

        if (rootDirectory.isBlank()) {
            throw new IllegalArgumentException("Document storage directory is required");
        }
        if (maxFileBytes <= 0) {
            throw new IllegalArgumentException("Document size limit must be positive");
        }

        this.rootDirectory = Path.of(rootDirectory).toAbsolutePath().normalize();
        this.maxFileBytes = maxFileBytes;
    }

    public StoredFile store(InputStream source) throws IOException {
        Files.createDirectories(rootDirectory);
        Path file = Files.createTempFile(rootDirectory, "doc-", ".bin");

        try {
            long bytesWritten = copyDocument(source, file);
            return new StoredFile(file.getFileName().toString(), bytesWritten);
        } catch (IOException | RuntimeException failure) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    public InputStream open(String storageKey) throws IOException {
        Path file = resolveStorageKey(storageKey);
        return Files.newInputStream(file, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
    }

    public void delete(String storageKey) throws IOException {
        Files.deleteIfExists(resolveStorageKey(storageKey));
    }

    private Path resolveStorageKey(String storageKey) {
        if (storageKey == null || !storageKey.matches("doc-[a-zA-Z0-9_-]+\\.bin")) {
            throw new IllegalArgumentException("Invalid document storage key");
        }
        return rootDirectory.resolve(storageKey);
    }

    private long copyDocument(InputStream source, Path file) throws IOException {
        byte[] buffer = new byte[8192];
        long total = 0;

        try (OutputStream output = Files.newOutputStream(file, StandardOpenOption.WRITE)) {
            int count;
            while ((count = source.read(buffer)) != -1) {
                if (count > maxFileBytes - total) {
                    throw new IllegalArgumentException("Document exceeds the upload size limit");
                }
                output.write(buffer, 0, count);
                total += count;
            }
        }

        if (total == 0) {
            throw new IllegalArgumentException("Document is empty");
        }
        return total;
    }

    public record StoredFile(String storageKey, long fileSizeBytes) {
    }
}