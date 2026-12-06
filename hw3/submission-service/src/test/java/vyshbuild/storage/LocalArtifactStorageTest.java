package vyshbuild.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import vyshbuild.domain.Artifact;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalArtifactStorageTest {
    private static final byte[] HELLO = "hello".getBytes(StandardCharsets.UTF_8);
    private static final String FILENAME = "hello.txt";
    private static final String HELLO_SHA256 =
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824";

    @TempDir
    Path tempDir;

    private Path storageRoot;
    private LocalArtifactStorage storage;

    @BeforeEach
    void setUp() {
        storageRoot = tempDir.resolve("artifacts");
        storage = new LocalArtifactStorage(storageRoot.toString());
        storage.init();
    }

    @Test
    void saveAndOpenArtifact() throws IOException {
        Artifact artifact = save(HELLO);
        String storageKey = artifact.getStorageKey();

        assertEquals(UUID.fromString(storageKey).toString(), storageKey);
        assertEquals(FILENAME, artifact.getOriginalFilename());
        assertEquals(HELLO.length, artifact.getSize());
        assertEquals(HELLO_SHA256, artifact.getChecksum());
        try (InputStream input = storage.open(storageKey)) {
            assertArrayEquals(HELLO, input.readAllBytes());
        }
    }

    @Test
    void saveFilesWithSameName() throws IOException {
        byte[] otherContent = {1, 2, 3};
        Artifact first = save(HELLO);
        Artifact second = save(otherContent);

        assertNotEquals(first.getStorageKey(), second.getStorageKey());
        assertArrayEquals(HELLO, Files.readAllBytes(storageRoot.resolve(first.getStorageKey())));
        assertArrayEquals(otherContent, Files.readAllBytes(storageRoot.resolve(second.getStorageKey())));
    }

    @Test
    void saveEmptyFile() throws IOException {
        Artifact artifact = save(new byte[0]);

        assertEquals(0, artifact.getSize());
        assertEquals(0, Files.size(storageRoot.resolve(artifact.getStorageKey())));
    }

    @Test
    void deleteArtifact() throws IOException {
        String storageKey = save(HELLO).getStorageKey();

        storage.delete(storageKey);

        assertFalse(Files.exists(storageRoot.resolve(storageKey)));
        assertDoesNotThrow(() -> storage.delete(storageKey));
    }

    @Test
    void rejectInvalidSaveArguments() throws IOException {
        assertThrows(IllegalArgumentException.class, () -> storage.save(null, FILENAME));

        String[] invalidFilenames = {null, "", "   ", "a".repeat(256)};
        for (String filename : invalidFilenames) {
            try (InputStream input = new ByteArrayInputStream(HELLO)) {
                assertThrows(IllegalArgumentException.class, () -> storage.save(input, filename));
            }
        }

        assertStorageIsEmpty();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"hello.txt", "/tmp/hello.txt", "../hello.txt", "1-1-1-1-1"})
    void rejectInvalidStorageKey(String storageKey) {
        assertThrows(IllegalArgumentException.class, () -> {
            try (InputStream ignored = storage.open(storageKey)) {
            }
        });
        assertThrows(IllegalArgumentException.class, () -> storage.delete(storageKey));
    }

    @Test
    void removePartialFileOnIOException() throws IOException {
        IOException failure = new IOException("Read failed");
        try (InputStream input = failingStream(failure)) {
            UncheckedIOException thrown =
                    assertThrows(UncheckedIOException.class, () -> storage.save(input, FILENAME));
            assertSame(failure, thrown.getCause());
        }

        assertStorageIsEmpty();
    }

    @Test
    void removePartialFileOnRuntimeException() throws IOException {
        IllegalStateException failure = new IllegalStateException("Read failed");
        try (InputStream input = failingStream(failure)) {
            IllegalStateException thrown =
                    assertThrows(IllegalStateException.class, () -> storage.save(input, FILENAME));
            assertSame(failure, thrown);
        }

        assertStorageIsEmpty();
    }

    private Artifact save(byte[] content) throws IOException {
        try (InputStream input = new ByteArrayInputStream(content)) {
            return storage.save(input, FILENAME);
        }
    }

    private void assertStorageIsEmpty() throws IOException {
        try (Stream<Path> files = Files.list(storageRoot)) {
            assertTrue(files.findAny().isEmpty());
        }
    }

    private static InputStream failingStream(Exception failure) {
        return new InputStream() {
            private final ByteArrayInputStream prefix = new ByteArrayInputStream(HELLO);

            @Override
            public int read() throws IOException {
                return failAtEnd(prefix.read());
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                return failAtEnd(prefix.read(buffer, offset, length));
            }

            private int failAtEnd(int result) throws IOException {
                if (result != -1) {
                    return result;
                }
                if (failure instanceof IOException ioException) {
                    throw ioException;
                }
                throw (RuntimeException) failure;
            }
        };
    }
}
