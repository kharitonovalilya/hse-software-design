package vyshbuild.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import vyshbuild.client.AnalysisClient;
import vyshbuild.client.SubmissionClient;
import vyshbuild.dto.AssignmentStatisticsResponse;
import vyshbuild.dto.BuildReportResponse;
import vyshbuild.dto.CheckResultResponse;
import vyshbuild.dto.SubmissionResponse;
import vyshbuild.dto.SubmissionWithReportResponse;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GatewayCompositionTest {
    private static final long ASSIGNMENT = 42L;
    private static final String STUDENT = "alice";

    private final SubmissionClient submissions = mock(SubmissionClient.class);
    private final AnalysisClient analysis = mock(AnalysisClient.class);
    private final GatewayService service = new GatewayService(submissions, analysis, new UpstreamRetry(Duration.ZERO));

    @Test
    void joinsUnorderedReportsAndSortsAllSubmissionsNewestFirst() {
        var older = submission(10, STUDENT, 1);
        var newer = submission(11, STUDENT, 2);
        var withoutReport = submission(12, "bob", 2);
        var oldReport = report(older, "PASSED", "PASSED");
        var newReport = report(newer, "FAILED", "FAILED");
        var attempts = List.of(older, withoutReport, newer);
        when(submissions.getAssignmentSubmissions(ASSIGNMENT)).thenReturn(attempts);
        when(analysis.getReports(ids(attempts))).thenReturn(List.of(newReport, oldReport));

        assertEquals(List.of(new SubmissionWithReportResponse(withoutReport, null),
                new SubmissionWithReportResponse(newer, newReport), new SubmissionWithReportResponse(older, oldReport)),
                service.getAssignmentReports(ASSIGNMENT));
        verify(analysis).getReports(ids(attempts));
    }

    @Test
    void skipsAnalysisServiceWhenAssignmentHasNoSubmissions() {
        when(submissions.getAssignmentSubmissions(ASSIGNMENT)).thenReturn(List.of());

        assertEquals(List.of(), service.getAssignmentReports(ASSIGNMENT));
        assertEquals(new AssignmentStatisticsResponse(ASSIGNMENT, 0, 0, 0, 0, 0, 0, null),
                service.getAssignmentStatistics(ASSIGNMENT));
        verifyNoInteractions(analysis);
    }

    @Test
    void propagatesBatchFailureInsteadOfReturningMissingReports() {
        var attempts = List.of(submission(10, STUDENT, 1));
        var failure = upstreamFailure(503);
        when(submissions.getAssignmentSubmissions(ASSIGNMENT)).thenReturn(attempts);
        when(analysis.getReports(ids(attempts))).thenThrow(failure);

        assertSame(failure, assertThrows(RestClientResponseException.class,
                () -> service.getAssignmentReports(ASSIGNMENT)));
    }

    @Test
    void returnsLatestSubmissionWithoutReportWhenAnalysisReturnsNotFound() {
        var latest = submission(10, STUDENT, 1);
        when(submissions.getLatestSubmission(ASSIGNMENT, STUDENT)).thenReturn(latest);
        var failure = upstreamFailure(500);
        when(analysis.getReport(latest.id())).thenThrow(upstreamFailure(404)).thenThrow(failure);

        assertEquals(new SubmissionWithReportResponse(latest, null), service.getLatestAttempt(ASSIGNMENT, STUDENT));

        assertSame(failure, assertThrows(RestClientResponseException.class,
                () -> service.getLatestAttempt(ASSIGNMENT, STUDENT)));
    }

    @Test
    void ranksByStatusThenApplicableCheckRatioThenTimeAndId() {
        var failed = submission(10, STUDENT, 5);
        var lowerRatio = submission(11, STUDENT, 4);
        var older = submission(20, STUDENT, 2);
        var lowerId = submission(13, STUDENT, 3);
        var best = submission(14, STUDENT, 3);
        var withoutReport = submission(15, STUDENT, 6);
        var attempts = List.of(failed, lowerRatio, older, lowerId, best, withoutReport);
        var bestReport = report(best, "PASSED", "PASSED", "FAILED", "NOT_APPLICABLE");
        when(submissions.getStudentSubmissions(ASSIGNMENT, STUDENT)).thenReturn(attempts);
        when(analysis.getReports(ids(attempts))).thenReturn(List.of(
                report(failed, "FAILED", "PASSED", "PASSED", "FAILED"),
                report(lowerRatio, "PASSED", "PASSED", "FAILED", "SKIPPED"),
                report(older, "PASSED", "PASSED", "FAILED"),
                report(lowerId, "PASSED", "PASSED", "SKIPPED"),
                bestReport
        ));

        assertEquals(new SubmissionWithReportResponse(best, bestReport), service.getBestAttempt(ASSIGNMENT, STUDENT));
    }

    @Test
    void rejectsBestAttemptWhenNoSubmissionHasAReport() {
        var attempts = List.of(submission(10, STUDENT, 1));
        when(submissions.getStudentSubmissions(ASSIGNMENT, STUDENT)).thenReturn(attempts);
        when(analysis.getReports(ids(attempts))).thenReturn(List.of());

        var failure = assertThrows(ResponseStatusException.class, () -> service.getBestAttempt(ASSIGNMENT, STUDENT));

        assertEquals(HttpStatus.NOT_FOUND, failure.getStatusCode());
        assertEquals("No analyzed submissions found for this student and assignment", failure.getReason());
    }

    @Test
    void countsAttemptsAndUniqueStudentsSeparately() {
        var first = submission(10, STUDENT, 1);
        var second = submission(11, STUDENT, 2);
        var failed = submission(12, "bob", 3);
        var withoutReport = submission(13, "carol", 4);
        var attempts = List.of(first, second, failed, withoutReport);
        when(submissions.getAssignmentSubmissions(ASSIGNMENT)).thenReturn(attempts);
        when(analysis.getReports(ids(attempts))).thenReturn(List.of(
                report(first, "PASSED", "PASSED"), report(second, "PASSED", "PASSED"), report(failed, "FAILED", "FAILED")
        ));

        assertEquals(new AssignmentStatisticsResponse(ASSIGNMENT, 4, 3, 2, 1, 1, 1, 2.0 / 3),
                service.getAssignmentStatistics(ASSIGNMENT));
    }

    @Test
    void leavesSuccessRateNullWhenSubmissionsHaveNotBeenAnalyzed() {
        var attempts = List.of(submission(10, STUDENT, 1));
        when(submissions.getAssignmentSubmissions(ASSIGNMENT)).thenReturn(attempts);
        when(analysis.getReports(ids(attempts))).thenReturn(List.of());

        assertEquals(new AssignmentStatisticsResponse(ASSIGNMENT, 1, 1, 0, 0, 1, 0, null),
                service.getAssignmentStatistics(ASSIGNMENT));
    }

    private SubmissionResponse submission(long id, String student, long seconds) {
        return new SubmissionResponse(new UUID(0, id), student, ASSIGNMENT, Instant.ofEpochSecond(seconds), null);
    }

    private BuildReportResponse report(SubmissionResponse submission, String status, String... checkStatuses) {
        List<CheckResultResponse> checks = new ArrayList<>();
        for (String checkStatus : checkStatuses) {
            checks.add(new CheckResultResponse("JAVA_SOURCES", checkStatus, true, "Check result"));
        }
        return new BuildReportResponse(UUID.randomUUID(), submission.id(), status, "PASSED".equals(status), checks);
    }

    private List<UUID> ids(List<SubmissionResponse> attempts) {
        return attempts.stream().map(SubmissionResponse::id).toList();
    }

    private RestClientResponseException upstreamFailure(int status) {
        return new RestClientResponseException("Upstream error", status, "", null, null, null);
    }
}
