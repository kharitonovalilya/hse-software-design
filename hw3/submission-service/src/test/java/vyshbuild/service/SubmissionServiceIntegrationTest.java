package vyshbuild.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import vyshbuild.domain.Submission;
import vyshbuild.domain.SubmissionData;
import vyshbuild.exception.IdempotencyConflictException;
import vyshbuild.repository.SubmissionRepository;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
class SubmissionServiceIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @TempDir
    static Path storageRoot;

    @Autowired
    private SubmissionService service;

    @Autowired
    private SubmissionRepository repository;

    private SubmissionData data;

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add("storage.root", storageRoot::toString);
    }

    @BeforeEach
    void resetState() throws IOException {
        repository.deleteAll();
        try (var files = Files.list(storageRoot)) {
            for (Path file : files.toList()) {
                Files.delete(file);
            }
        }
        data = new SubmissionData("student", 1L, UUID.randomUUID());
    }

    @Test
    void identicalRepeatReturnsOriginalSubmission() throws IOException {
        Submission first = submit("original");
        Instant originalSubmittedAt = repository.findById(first.getId()).orElseThrow().getSubmittedAt();
        Submission repeat = submit("original");

        assertEquals(first.getId(), repeat.getId());
        assertEquals(originalSubmittedAt, repeat.getSubmittedAt());
        assertOnlySubmissionAndArtifact(first, "original");
    }

    @Test
    void differentContentWithSameKeyKeepsOriginalSubmission() throws IOException {
        Submission first = submit("original");

        assertThrows(IdempotencyConflictException.class, () -> submit("different"));

        assertOnlySubmissionAndArtifact(first, "original");
    }

    @Test
    void concurrentIdenticalRequestsReturnTheSameSubmission() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CyclicBarrier start = new CyclicBarrier(2);
            Future<Submission> first = startRequest(executor, start, "same");
            Future<Submission> second = startRequest(executor, start, "same");

            Submission firstResult = first.get(20, TimeUnit.SECONDS);
            Submission secondResult = second.get(20, TimeUnit.SECONDS);

            assertEquals(firstResult.getId(), secondResult.getId());
            assertOnlySubmissionAndArtifact(firstResult, "same");
        } finally {
            stopExecutor(executor);
        }
    }

    @Test
    void concurrentDifferentRequestsHaveOneWinnerAndOneConflict() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CyclicBarrier start = new CyclicBarrier(2);
            List<String> contents = List.of("first", "second");
            List<Future<Submission>> results = List.of(
                    startRequest(executor, start, contents.get(0)),
                    startRequest(executor, start, contents.get(1))
            );

            Submission winner = null;
            String winningContent = null;
            int successes = 0;
            int conflicts = 0;
            for (int i = 0; i < results.size(); i++) {
                try {
                    winner = results.get(i).get(20, TimeUnit.SECONDS);
                    winningContent = contents.get(i);
                    successes++;
                } catch (ExecutionException exception) {
                    assertInstanceOf(IdempotencyConflictException.class, exception.getCause());
                    conflicts++;
                }
            }

            assertEquals(1, successes);
            assertEquals(1, conflicts);
            assertOnlySubmissionAndArtifact(winner, winningContent);
        } finally {
            stopExecutor(executor);
        }
    }

    private Future<Submission> startRequest(ExecutorService executor, CyclicBarrier start, String content) {
        return executor.submit(() -> {
            start.await(10, TimeUnit.SECONDS);
            return submit(content);
        });
    }

    private void stopExecutor(ExecutorService executor) throws InterruptedException {
        executor.shutdownNow();
        assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS), "Request threads did not terminate");
    }

    private Submission submit(String content) throws IOException {
        try (var input = new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8))) {
            return service.createSubmission(data, input, "submission.zip");
        }
    }

    private void assertOnlySubmissionAndArtifact(Submission expected, String content) throws IOException {
        Submission stored = repository.findById(expected.getId()).orElseThrow();
        assertEquals(1, repository.count());
        assertEquals(expected.getArtifact().getStorageKey(), stored.getArtifact().getStorageKey());

        Path artifact = storageRoot.resolve(stored.getArtifact().getStorageKey());
        try (var files = Files.list(storageRoot)) {
            assertEquals(List.of(artifact), files.toList());
        }
        assertArrayEquals(content.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(artifact));
    }
}
