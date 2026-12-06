package vyshbuild.dto;

import java.time.Instant;
import java.util.UUID;

public record SubmissionResponse(UUID id, String studentId, Long assignmentId, Instant submittedAt,
                                 ArtifactResponse artifact) {
}
