package vyshbuild.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "submissions")
public class Submission {
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "student_id", nullable = false)
    private String studentId;

    @Column(name = "assignment_id", nullable = false)
    private Long assignmentId;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    @Column(name = "idempotency_key", nullable = false, unique = true)
    private UUID idempotencyKey;

    @Embedded
    private Artifact artifact;

    public Submission(UUID id, SubmissionData data, Instant submittedAt, Artifact artifact) {
        this.id = Objects.requireNonNull(id, "id");
        Objects.requireNonNull(data, "data");
        this.studentId = data.studentId();
        this.assignmentId = data.assignmentId();
        this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt");
        this.idempotencyKey = data.idempotencyKey();
        this.artifact = Objects.requireNonNull(artifact, "artifact");
    }
}
