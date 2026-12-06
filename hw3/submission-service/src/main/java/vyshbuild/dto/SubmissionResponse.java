package vyshbuild.dto;

import vyshbuild.domain.Submission;

import java.time.Instant;
import java.util.UUID;

public record SubmissionResponse(
        UUID id,
        String studentId,
        Long assignmentId,
        Instant submittedAt,
        ArtifactResponse artifact
) {
    public static SubmissionResponse from(Submission submission) {
        return new SubmissionResponse(
                submission.getId(),
                submission.getStudentId(),
                submission.getAssignmentId(),
                submission.getSubmittedAt(),
                ArtifactResponse.from(submission.getArtifact())
        );
    }
}
