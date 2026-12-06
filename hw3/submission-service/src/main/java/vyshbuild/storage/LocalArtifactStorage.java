package vyshbuild.storage;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import vyshbuild.domain.Artifact;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

@Component
public class LocalArtifactStorage implements ArtifactStorage{

    private final Path storageRoot;

    public LocalArtifactStorage(@Value("${storage.root}") String storageRoot) {
        this.storageRoot = Path.of(storageRoot);
    }

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(storageRoot);
        } catch (IOException e) {
            throw new UncheckedIOException(
                    "Failed to initialize artifact storage", e
            );
        }
    }

    @Override
    public Artifact save(InputStream content, String originalFileName) {
        if (content == null) {
            throw new IllegalArgumentException("Content must not be null");
        }
        if (originalFileName == null || originalFileName.isBlank()) {
            throw new IllegalArgumentException(
                    "Original filename must not be blank"
            );
        }
        if (originalFileName.length() > 255) {
            throw new IllegalArgumentException(
                    "Original filename is too long"
            );
        }
        String storageKey = UUID.randomUUID().toString();
        Path destination = storageRoot.resolve(storageKey);
        long size;
        MessageDigest messageDigest;
        try {
            messageDigest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
        DigestInputStream digestStream = new DigestInputStream(content, messageDigest);
        try {
            Files.createFile(destination);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to create file", e);
        }
        try (OutputStream outputStream = Files.newOutputStream(destination)) {
            size = digestStream.transferTo(outputStream);
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(destination);
            } catch (IOException cleanupException) {
                e.addSuppressed(cleanupException);
            }
            if (e instanceof IOException ioException) {
                throw new UncheckedIOException("Failed to save artifact", ioException);
            }
            throw (RuntimeException) e;
        }
        byte[] hash = messageDigest.digest();
        String checksum = HexFormat.of().formatHex(hash);
        return new Artifact(
                storageKey,
                originalFileName,
                size,
                checksum
        );
    }

    @Override
    public InputStream open(String storageKey) {
        Path destination = resolvePath(storageKey);
        try {
            return Files.newInputStream(destination);
        } catch (IOException e) {
            throw new UncheckedIOException(
                    "Failed to open file", e
            );
        }
    }

    @Override
    public void delete(String storageKey) {
        Path destination = resolvePath(storageKey);
        try {
            Files.deleteIfExists(destination);
        } catch (IOException e) {
            throw new UncheckedIOException(
                    "Failed to delete file", e
            );
        }
    }

    private Path resolvePath(String storageKey) {
        if (storageKey == null || !UUID.fromString(storageKey).toString().equals(storageKey)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return storageRoot.resolve(storageKey);
    }
}
