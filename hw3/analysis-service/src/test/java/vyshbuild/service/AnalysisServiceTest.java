package vyshbuild.service;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import vyshbuild.analysis.BuildAnalyzer;
import vyshbuild.client.SubmissionClient;
import vyshbuild.domain.BuildReport;
import vyshbuild.domain.CheckCode;
import vyshbuild.domain.CheckResult;
import vyshbuild.domain.CheckStatus;
import vyshbuild.exception.ArtifactReadException;
import vyshbuild.repository.BuildReportRepository;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AnalysisServiceTest {
    private final UUID submissionId = UUID.randomUUID();
    private final BuildReportRepository repository = mock(BuildReportRepository.class);
    private final SubmissionClient client = mock(SubmissionClient.class);
    private final BuildAnalyzer analyzer = mock(BuildAnalyzer.class);
    private final AnalysisService service = new AnalysisService(repository, client, analyzer);

    @Test
    void returnsExistingReportWithoutFetchingTheArtifact() {
        BuildReport existing = failedReport();
        when(repository.findBySubmissionId(submissionId)).thenReturn(Optional.of(existing));

        assertSame(existing, service.createReport(submissionId));

        verifyNoInteractions(client, analyzer);
        verify(repository, never()).save(any());
    }

    @Test
    void analyzesTheArtifactAndSavesAFailedReport() {
        BuildReport report = failedReport();
        when(repository.findBySubmissionId(submissionId)).thenReturn(Optional.empty());
        useArtifactCallback();
        when(analyzer.analyze(eq(submissionId), any())).thenReturn(report);
        when(repository.save(report)).thenReturn(report);

        assertSame(report, service.createReport(submissionId));

        verify(repository).save(report);
    }

    @Test
    void returnsTheSavedReportAfterAConcurrentInsert() {
        BuildReport candidate = failedReport();
        BuildReport winner = failedReport();
        when(repository.findBySubmissionId(submissionId))
                .thenReturn(Optional.empty()).thenReturn(Optional.of(winner));
        useArtifactCallback();
        when(analyzer.analyze(eq(submissionId), any())).thenReturn(candidate);
        when(repository.save(candidate)).thenThrow(new DataIntegrityViolationException("Duplicate submission"));

        assertSame(winner, service.createReport(submissionId));
    }

    @Test
    void rethrowsSaveFailureWhenNoReportIsFound() {
        BuildReport report = failedReport();
        var failure = new DataIntegrityViolationException("Insert rejected");
        when(repository.findBySubmissionId(submissionId)).thenReturn(Optional.empty());
        useArtifactCallback();
        when(analyzer.analyze(eq(submissionId), any())).thenReturn(report);
        when(repository.save(report)).thenThrow(failure);

        assertSame(failure, assertThrows(DataIntegrityViolationException.class,
                () -> service.createReport(submissionId)));
    }

    @Test
    void doesNotSaveWhenReadingTheArtifactFails() {
        var failure = new ArtifactReadException(new IOException("Artifact read failed"));
        when(repository.findBySubmissionId(submissionId)).thenReturn(Optional.empty());
        useArtifactCallback();
        when(analyzer.analyze(eq(submissionId), any())).thenThrow(failure);

        assertSame(failure, assertThrows(ArtifactReadException.class, () -> service.createReport(submissionId)));

        verify(repository, never()).save(any());
    }

    private void useArtifactCallback() {
        when(client.<BuildReport>withArtifact(eq(submissionId), any())).thenAnswer(invocation -> {
            Function<InputStream, BuildReport> action = invocation.getArgument(1);
            try (var content = new ByteArrayInputStream(new byte[0])) {
                return action.apply(content);
            }
        });
    }

    private BuildReport failedReport() {
        return new BuildReport(UUID.randomUUID(), submissionId, List.of(
                new CheckResult(CheckCode.ARCHIVE_FORMAT, CheckStatus.FAILED, true, "Invalid archive")
        ));
    }
}
