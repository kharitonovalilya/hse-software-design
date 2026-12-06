package vyshbuild.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import vyshbuild.domain.Submission;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SubmissionRepository extends JpaRepository<Submission, UUID> {
    Optional<Submission> findByIdempotencyKey(UUID idempotencyKey);

    List<Submission> findAllByAssignmentId(Long assignmentId);

    List<Submission> findAllByStudentIdAndAssignmentIdOrderBySubmittedAtDescIdDesc(
            String studentId, Long assignmentId
    );

    Optional<Submission> findFirstByStudentIdAndAssignmentIdOrderBySubmittedAtDescIdDesc(
            String studentId, Long assignmentId
    );
}
