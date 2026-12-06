package vyshbuild.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.TransactionSystemException;
import vyshbuild.domain.Artifact;
import vyshbuild.domain.SubmissionData;
import vyshbuild.repository.SubmissionRepository;
import vyshbuild.storage.ArtifactStorage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubmissionServiceTest {
    private static final String STORAGE_KEY = "artifact-key";
    private static final String FILENAME = "submission.zip";

    private final ArtifactStorage storage = mock(ArtifactStorage.class);
    private final SubmissionRepository repository = mock(SubmissionRepository.class);
    private final SubmissionService service = new SubmissionService(storage, repository);
    private final SubmissionData data = new SubmissionData("student", 1L, UUID.randomUUID());

    @BeforeEach
    void stubArtifactSave() {
        when(storage.save(any(), eq(FILENAME)))
                .thenReturn(new Artifact(STORAGE_KEY, FILENAME, 0, "0".repeat(64)));
    }

    @Test
    void deletesArtifactWhenLookupFails() throws IOException {
        var failure = new IllegalStateException("Lookup failed");
        when(repository.findByIdempotencyKey(data.idempotencyKey())).thenThrow(failure);

        assertCreationFailsWith(failure);

        verify(storage).delete(STORAGE_KEY);
        verify(repository, never()).save(any());
    }

    @Test
    void deletesArtifactWhenSaveIsRejectedAndNoSubmissionExists() throws IOException {
        var failure = new DataIntegrityViolationException("Insert rejected");
        when(repository.findByIdempotencyKey(data.idempotencyKey())).thenReturn(Optional.empty());
        when(repository.save(any())).thenThrow(failure);

        assertCreationFailsWith(failure);

        verify(storage).delete(STORAGE_KEY);
        verify(repository, times(2)).findByIdempotencyKey(data.idempotencyKey());
    }

    @Test
    void keepsArtifactWhenSaveOutcomeIsUnknown() throws IOException {
        var failure = new TransactionSystemException("Commit outcome unknown");
        when(repository.findByIdempotencyKey(data.idempotencyKey())).thenReturn(Optional.empty());
        when(repository.save(any())).thenThrow(failure);

        assertCreationFailsWith(failure);

        verify(storage, never()).delete(STORAGE_KEY);
    }

    private void assertCreationFailsWith(RuntimeException failure) throws IOException {
        try (var content = new ByteArrayInputStream(new byte[0])) {
            assertSame(failure, assertThrows(failure.getClass(),
                    () -> service.createSubmission(data, content, FILENAME)));
        }
    }
}
