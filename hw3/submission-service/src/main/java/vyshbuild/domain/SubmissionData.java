package vyshbuild.domain;

import java.util.UUID;

public record SubmissionData(String studentId, Long assignmentId, UUID idempotencyKey) {
    public SubmissionData {
        if (studentId == null || studentId.isBlank()) {
            throw new IllegalArgumentException("studentId must not be blank");
        }
        if (studentId.length() > 255) {
            throw new IllegalArgumentException("studentId must not exceed 255 characters");
        }
        if (assignmentId == null || assignmentId <= 0) {
            throw new IllegalArgumentException("assignmentId must be positive");
        }
        if (idempotencyKey == null) {
            throw new IllegalArgumentException("idempotencyKey must not be null");
        }
    }
}
