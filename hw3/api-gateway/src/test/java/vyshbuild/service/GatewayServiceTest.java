package vyshbuild.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import vyshbuild.client.AnalysisClient;
import vyshbuild.client.SubmissionClient;
import vyshbuild.dto.BuildReportResponse;
import vyshbuild.dto.SubmissionResponse;
import vyshbuild.exception.AnalysisIncompleteException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GatewayServiceTest {
    private final SubmissionClient submissions = mock(SubmissionClient.class);
    private final AnalysisClient analysis = mock(AnalysisClient.class);
    private final GatewayService service = new GatewayService(submissions, analysis, new UpstreamRetry(Duration.ZERO));
    private final UUID key = UUID.randomUUID();
    private final UUID submissionId = UUID.randomUUID();
    private final MockMultipartFile file = new MockMultipartFile("file", "project.zip", null, new byte[0]);

    @Test
    void createsSubmissionAndReturnsReport() {
        stubSubmission();
        BuildReportResponse report = report(true);
        when(analysis.createReport(submissionId)).thenReturn(report);

        assertSame(report, service.submitForGrading("student", 1L, file, key));
    }

    @Test
    void returnsFailedReportWithoutRetrying() {
        stubSubmission();
        BuildReportResponse report = report(false);
        when(analysis.createReport(submissionId)).thenReturn(report);

        assertSame(report, service.submitForGrading("student", 1L, file, key));

        verify(analysis).createReport(submissionId);
    }

    @Test
    void doesNotCallAnalysisWhenSubmissionFails() {
        var failure = new RestClientResponseException("Rejected", 409, "", null, null, null);
        when(submissions.createSubmission("student", 1L, file, key)).thenThrow(failure);

        assertSame(failure, assertThrows(RestClientResponseException.class,
                () -> service.submitForGrading("student", 1L, file, key)));

        verifyNoInteractions(analysis);
    }

    @Test
    void includesSubmissionIdAfterAnalysisRetriesAreExhausted() {
        stubSubmission();
        var failure = new ResourceAccessException("Analysis unavailable");
        when(analysis.createReport(submissionId)).thenThrow(failure);

        AnalysisIncompleteException result = assertThrows(AnalysisIncompleteException.class,
                () -> service.submitForGrading("student", 1L, file, key));

        assertEquals(submissionId, result.getSubmissionId());
        assertSame(failure, result.getCause());
        verify(submissions).createSubmission("student", 1L, file, key);
        verify(analysis, times(3)).createReport(submissionId);
    }

    @Test
    void createsReportForExistingSubmissionWithoutUploadingAgain() {
        BuildReportResponse report = report(true);
        when(analysis.createReport(submissionId)).thenReturn(report);

        assertSame(report, service.createReport(submissionId));

        verifyNoInteractions(submissions);
    }

    private void stubSubmission() {
        when(submissions.createSubmission("student", 1L, file, key))
                .thenReturn(new SubmissionResponse(submissionId, "student", 1L, Instant.EPOCH, null));
    }

    private BuildReportResponse report(boolean successful) {
        return new BuildReportResponse(UUID.randomUUID(), submissionId, successful ? "PASSED" : "FAILED",
                successful, List.of());
    }
}
