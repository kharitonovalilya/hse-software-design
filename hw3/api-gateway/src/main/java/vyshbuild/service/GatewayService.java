package vyshbuild.service;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import vyshbuild.client.AnalysisClient;
import vyshbuild.client.SubmissionClient;
import vyshbuild.dto.AssignmentStatisticsResponse;
import vyshbuild.dto.BuildReportResponse;
import vyshbuild.dto.CheckResultResponse;
import vyshbuild.dto.SubmissionResponse;
import vyshbuild.dto.SubmissionWithReportResponse;
import vyshbuild.exception.AnalysisIncompleteException;

import java.io.InputStream;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

@Service
public class GatewayService {
    private static final Comparator<SubmissionWithReportResponse> BY_SUBMISSION_TIME = Comparator
            .comparing((SubmissionWithReportResponse entry) -> entry.submission().submittedAt())
            .thenComparing(entry -> entry.submission().id());

    private final SubmissionClient submissionClient;
    private final AnalysisClient analysisClient;
    private final UpstreamRetry retry;

    public GatewayService(SubmissionClient submissionClient, AnalysisClient analysisClient, UpstreamRetry retry) {
        this.submissionClient = submissionClient;
        this.analysisClient = analysisClient;
        this.retry = retry;
    }

    public BuildReportResponse submitForGrading(String studentId, Long assignmentId, MultipartFile file, UUID key) {
        SubmissionResponse submission = retry.execute(
                () -> submissionClient.createSubmission(studentId, assignmentId, file, key));
        try {
            return createReport(submission.id());
        } catch (RestClientException failure) {
            throw new AnalysisIncompleteException(submission.id(), failure);
        }
    }

    public SubmissionResponse getSubmission(UUID submissionId) {
        return retry.execute(() -> submissionClient.getSubmission(submissionId));
    }

    public BuildReportResponse getReport(UUID submissionId) {
        return retry.execute(() -> analysisClient.getReport(submissionId));
    }

    public BuildReportResponse createReport(UUID submissionId) {
        return retry.execute(() -> analysisClient.createReport(submissionId));
    }

    public List<SubmissionWithReportResponse> getAssignmentReports(Long assignmentId) {
        List<SubmissionResponse> submissions = retry.execute(() -> submissionClient.getAssignmentSubmissions(assignmentId));
        return withReports(submissions).stream().sorted(BY_SUBMISSION_TIME.reversed()).toList();
    }

    public SubmissionWithReportResponse getLatestAttempt(Long assignmentId, String studentId) {
        SubmissionResponse submission = retry.execute(() -> submissionClient.getLatestSubmission(assignmentId, studentId));
        try {
            return new SubmissionWithReportResponse(submission, getReport(submission.id()));
        } catch (RestClientResponseException failure) {
            if (failure.getStatusCode().value() != 404) {
                throw failure;
            }
            return new SubmissionWithReportResponse(submission, null);
        }
    }

    public SubmissionWithReportResponse getBestAttempt(Long assignmentId, String studentId) {
        List<SubmissionResponse> submissions = retry.execute(
                () -> submissionClient.getStudentSubmissions(assignmentId, studentId));
        return withReports(submissions).stream()
                .filter(entry -> entry.report() != null)
                .max(Comparator.comparing((SubmissionWithReportResponse entry) -> isPassed(entry.report()))
                        .thenComparingDouble(entry -> passedCheckRatio(entry.report()))
                        .thenComparing(BY_SUBMISSION_TIME))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No analyzed submissions found for this student and assignment"));
    }

    public AssignmentStatisticsResponse getAssignmentStatistics(Long assignmentId) {
        List<SubmissionResponse> submissions = retry.execute(() -> submissionClient.getAssignmentSubmissions(assignmentId));
        Set<String> students = new HashSet<>();
        Set<String> successfulStudents = new HashSet<>();
        long passed = 0;
        long failed = 0;
        for (SubmissionWithReportResponse entry : withReports(submissions)) {
            String studentId = entry.submission().studentId();
            students.add(studentId);
            if (entry.report() == null) {
                continue;
            }
            if (isPassed(entry.report())) {
                passed++;
                successfulStudents.add(studentId);
            } else {
                failed++;
            }
        }
        long analyzed = passed + failed;
        Double successRate = analyzed == 0 ? null : (double) passed / analyzed;
        return new AssignmentStatisticsResponse(assignmentId, submissions.size(), students.size(), passed, failed,
                submissions.size() - analyzed, successfulStudents.size(), successRate);
    }

    public void downloadArtifact(UUID submissionId, BiConsumer<HttpHeaders, InputStream> write) {
        retry.execute(() -> {
            submissionClient.downloadArtifact(submissionId, write);
            return null;
        });
    }

    private List<SubmissionWithReportResponse> withReports(List<SubmissionResponse> submissions) {
        if (submissions.isEmpty()) {
            return List.of();
        }

        List<UUID> ids = submissions.stream().map(SubmissionResponse::id).toList();
        List<BuildReportResponse> reports = retry.execute(() -> analysisClient.getReports(ids));
        Map<UUID, BuildReportResponse> reportsBySubmission = new HashMap<>();
        for (BuildReportResponse report : reports) {
            reportsBySubmission.put(report.submissionId(), report);
        }
        return submissions.stream()
                .map(submission -> new SubmissionWithReportResponse(submission, reportsBySubmission.get(submission.id())))
                .toList();
    }

    private static boolean isPassed(BuildReportResponse report) {
        return "PASSED".equals(report.status());
    }

    private static double passedCheckRatio(BuildReportResponse report) {
        int applicable = 0;
        int passed = 0;
        for (CheckResultResponse check : report.results()) {
            if ("NOT_APPLICABLE".equals(check.status())) {
                continue;
            }
            applicable++;
            if ("PASSED".equals(check.status())) {
                passed++;
            }
        }
        return applicable == 0 ? 0 : (double) passed / applicable;
    }
}
