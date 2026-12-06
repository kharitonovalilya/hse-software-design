package vyshbuild.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.SchemaProperty;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vyshbuild.dto.AssignmentStatisticsResponse;
import vyshbuild.dto.BuildReportResponse;
import vyshbuild.dto.SubmissionResponse;
import vyshbuild.dto.SubmissionWithReportResponse;
import vyshbuild.service.GatewayService;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;

@ApiResponse(responseCode = "400", description = "Invalid request",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "502", description = "Unexpected upstream response",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "503", description = "Upstream service unavailable",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "504", description = "Upstream service timed out",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
@RestController
@RequiredArgsConstructor
public class GatewayController {
    private static final List<String> ARTIFACT_HEADERS =
            List.of(HttpHeaders.CONTENT_TYPE, HttpHeaders.CONTENT_DISPOSITION, HttpHeaders.CONTENT_LENGTH);

    private final GatewayService service;

    @Operation(summary = "Submit a Java project for grading", tags = "Submissions", description = """
            Reuse the same Idempotency-Key when retrying the same submission.
            If the submission was saved but analysis could not be confirmed, the 502, 503, or 504 ProblemDetail
            includes submissionId (UUID), retryMethod (PUT), and retryPath for completing analysis without uploading again.
            """, requestBody = @RequestBody(required = true, content = @Content(
            mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
            schema = @Schema(type = "object", requiredProperties = {"studentId", "assignmentId", "file"}),
            schemaProperties = {
                    @SchemaProperty(name = "studentId", schema = @Schema(type = "string", minLength = 1, maxLength = 255)),
                    @SchemaProperty(name = "assignmentId", schema = @Schema(type = "integer", format = "int64", minimum = "1")),
                    @SchemaProperty(name = "file", schema = @Schema(type = "string", format = "binary", description = "ZIP archive"))
            }
    )))
    @ApiResponse(responseCode = "200", description = "Build report with status PASSED or FAILED")
    @ApiResponse(responseCode = "409", description = "Idempotency key already used for a different submission",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping(path = "/submissions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BuildReportResponse submitForGrading(
            @Parameter(hidden = true)
            @RequestParam("studentId") @NotBlank @Size(max = 255) String studentId,
            @Parameter(hidden = true)
            @RequestParam("assignmentId") @Positive Long assignmentId,
            @Parameter(hidden = true)
            @RequestParam("file") MultipartFile file,
            @Parameter(description = "Reuse the same UUID when retrying this submission")
            @RequestHeader("Idempotency-Key") UUID idempotencyKey
    ) {
        return service.submitForGrading(studentId, assignmentId, file, idempotencyKey);
    }

    @Operation(summary = "Get submission metadata", tags = "Submissions")
    @ApiResponse(responseCode = "200", description = "Submission metadata")
    @ApiResponse(responseCode = "404", description = "Submission not found",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/submissions/{submissionId}")
    public SubmissionResponse getSubmission(@PathVariable("submissionId") UUID submissionId) {
        return service.getSubmission(submissionId);
    }

    @Operation(summary = "Get the saved build report", tags = "Build reports")
    @ApiResponse(responseCode = "200", description = "Build report with status PASSED or FAILED")
    @ApiResponse(responseCode = "404", description = "Build report not found",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/submissions/{submissionId}/report")
    public BuildReportResponse getReport(@PathVariable("submissionId") UUID submissionId) {
        return service.getReport(submissionId);
    }

    @Operation(summary = "Create or retrieve a build report without uploading again", tags = "Build reports")
    @ApiResponse(responseCode = "200", description = "Build report with status PASSED or FAILED")
    @ApiResponse(responseCode = "404", description = "Submission not found",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @PutMapping("/submissions/{submissionId}/report")
    public BuildReportResponse createReport(@PathVariable("submissionId") UUID submissionId) {
        return service.createReport(submissionId);
    }

    @Operation(summary = "List submissions and reports for an assignment", tags = "Assignment analytics")
    @ApiResponse(responseCode = "200", description = "Submissions and available reports")
    @GetMapping("/assignments/{assignmentId}/reports")
    public List<SubmissionWithReportResponse> getAssignmentReports(
            @PathVariable("assignmentId") @Positive Long assignmentId
    ) {
        return service.getAssignmentReports(assignmentId);
    }

    @Operation(summary = "Get a student's latest attempt", tags = "Assignment analytics")
    @ApiResponse(responseCode = "200", description = "Latest submission and its report, if available")
    @ApiResponse(responseCode = "404", description = "Student has no submissions for the assignment",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/assignments/{assignmentId}/submissions/latest")
    public SubmissionWithReportResponse getLatestAttempt(
            @PathVariable("assignmentId") @Positive Long assignmentId,
            @RequestParam("studentId") @NotBlank @Size(max = 255) String studentId
    ) {
        return service.getLatestAttempt(assignmentId, studentId);
    }

    @Operation(summary = "Get a student's best analyzed attempt", tags = "Assignment analytics")
    @ApiResponse(responseCode = "200", description = "Best analyzed submission")
    @ApiResponse(responseCode = "404", description = "Student has no analyzed submissions for the assignment",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/assignments/{assignmentId}/submissions/best")
    public SubmissionWithReportResponse getBestAttempt(
            @PathVariable("assignmentId") @Positive Long assignmentId,
            @RequestParam("studentId") @NotBlank @Size(max = 255) String studentId
    ) {
        return service.getBestAttempt(assignmentId, studentId);
    }

    @Operation(summary = "Get assignment statistics", tags = "Assignment analytics")
    @ApiResponse(responseCode = "200", description = "Statistics for the assignment")
    @GetMapping("/assignments/{assignmentId}/statistics")
    public AssignmentStatisticsResponse getAssignmentStatistics(
            @PathVariable("assignmentId") @Positive Long assignmentId
    ) {
        return service.getAssignmentStatistics(assignmentId);
    }

    @Operation(summary = "Download the original artifact", tags = "Submissions")
    @ApiResponse(responseCode = "200", description = "Artifact bytes",
            content = @Content(mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                    schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "404", description = "Submission not found",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/submissions/{submissionId}/artifact")
    public void downloadArtifact(@PathVariable("submissionId") UUID submissionId, HttpServletResponse response)
            throws IOException {
        try {
            service.downloadArtifact(submissionId, (headers, body) -> {
                for (String name : ARTIFACT_HEADERS) {
                    String value = headers.getFirst(name);
                    if (value != null) {
                        response.setHeader(name, value);
                    }
                }
                try {
                    response.flushBuffer();
                    body.transferTo(response.getOutputStream());
                } catch (IOException failure) {
                    throw new UncheckedIOException(failure);
                }
            });
        } catch (UncheckedIOException failure) {
            throw failure.getCause();
        }
    }
}
