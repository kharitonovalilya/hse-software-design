package vyshbuild.controller;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vyshbuild.domain.Artifact;
import vyshbuild.domain.Submission;
import vyshbuild.domain.SubmissionData;
import vyshbuild.dto.SubmissionResponse;
import vyshbuild.service.SubmissionService;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
public class SubmissionController {
    private final SubmissionService submissionService;

    public SubmissionController(SubmissionService submissionService) {
        this.submissionService = submissionService;
    }

    @PostMapping(path = "/submissions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SubmissionResponse createSubmission(
            @RequestParam("studentId") String studentId,
            @RequestParam("assignmentId") Long assignmentId,
            @RequestParam("file") MultipartFile file,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey
    ) throws IOException {
        SubmissionData data = new SubmissionData(studentId, assignmentId, idempotencyKey);
        try (InputStream content = file.getInputStream()) {
            return SubmissionResponse.from(
                    submissionService.createSubmission(data, content, file.getOriginalFilename())
            );
        }
    }

    @GetMapping("/submissions/{id}")
    public SubmissionResponse getSubmission(@PathVariable("id") UUID id) {
        return SubmissionResponse.from(submissionService.getSubmission(id));
    }

    @GetMapping("/submissions/{id}/artifact")
    public ResponseEntity<InputStreamResource> getArtifact(@PathVariable("id") UUID id) {
        Submission submission = submissionService.getSubmission(id);
        Artifact artifact = submission.getArtifact();
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(artifact.getOriginalFilename(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(artifact.getSize())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(new InputStreamResource(submissionService.openArtifact(submission)));
    }

    @GetMapping("/assignments/{assignmentId}/submissions")
    public List<SubmissionResponse> getSubmissions(
            @PathVariable("assignmentId") @Positive Long assignmentId,
            @RequestParam(name = "studentId", required = false) String studentId
    ) {
        if (studentId != null && studentId.isBlank()) {
            throw new IllegalArgumentException("studentId must not be blank");
        }

        List<Submission> submissions = studentId == null
                ? submissionService.getSubmissionsByAssignment(assignmentId)
                : submissionService.getStudentSubmissions(studentId, assignmentId);
        return submissions.stream().map(SubmissionResponse::from).toList();
    }

    @GetMapping("/assignments/{assignmentId}/submissions/latest")
    public SubmissionResponse getLastSubmission(
            @PathVariable("assignmentId") @Positive Long assignmentId,
            @RequestParam("studentId") @NotBlank String studentId
    ) {
        return SubmissionResponse.from(submissionService.getLastSubmission(studentId, assignmentId));
    }
}
