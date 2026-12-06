package vyshbuild.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vyshbuild.domain.Artifact;
import vyshbuild.domain.Submission;
import vyshbuild.domain.SubmissionData;
import vyshbuild.exception.IdempotencyConflictException;
import vyshbuild.exception.SubmissionNotFoundException;
import vyshbuild.repository.SubmissionRepository;
import vyshbuild.storage.ArtifactStorage;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class SubmissionService {

    private final ArtifactStorage artifactStorage;
    private final SubmissionRepository submissionRepository;

    public SubmissionService(ArtifactStorage artifactStorage, SubmissionRepository submissionRepository) {
        this.artifactStorage = artifactStorage;
        this.submissionRepository = submissionRepository;
    }

    @Transactional(propagation = Propagation.NEVER)
    public Submission createSubmission(
            SubmissionData data,
            InputStream content,
            String originalFilename
    ) {
        Objects.requireNonNull(data, "data");
        Instant submittedAt = Instant.now();
        Artifact artifact = artifactStorage.save(content, originalFilename);
        String storageKey = artifact.getStorageKey();
        Optional<Submission> existingSubmission;
        Submission submission;
        try {
            existingSubmission = submissionRepository.findByIdempotencyKey(data.idempotencyKey());
            submission = existingSubmission.orElseGet(
                    () -> new Submission(UUID.randomUUID(), data, submittedAt, artifact)
            );
        } catch (RuntimeException failure) {
            deleteAfterFailure(storageKey, failure);
            throw failure;
        }

        if (existingSubmission.isPresent()) {
            artifactStorage.delete(storageKey);
            return resolveRepeat(submission, data, artifact);
        }

        try {
            return submissionRepository.save(submission);
        } catch (DataIntegrityViolationException failure) {
            deleteAfterFailure(storageKey, failure);
            Submission existing = submissionRepository.findByIdempotencyKey(data.idempotencyKey())
                    .orElseThrow(() -> failure);
            return resolveRepeat(existing, data, artifact);
        } catch (UnexpectedRollbackException failure) {
            deleteAfterFailure(storageKey, failure);
            throw failure;
        }
    }

    public Submission getSubmission(UUID id) {
        return submissionRepository.findById(id)
                .orElseThrow(() -> new SubmissionNotFoundException("Submission not found"));
    }

    public List<Submission> getSubmissionsByAssignment(Long assignmentId) {
        return submissionRepository.findAllByAssignmentId(assignmentId);
    }

    public List<Submission> getStudentSubmissions(String studentId, Long assignmentId) {
        return submissionRepository.findAllByStudentIdAndAssignmentIdOrderBySubmittedAtDescIdDesc(
                studentId, assignmentId
        );
    }

    public Submission getLastSubmission(String studentId, Long assignmentId) {
        return submissionRepository.findFirstByStudentIdAndAssignmentIdOrderBySubmittedAtDescIdDesc(
                studentId, assignmentId
        ).orElseThrow(() -> new SubmissionNotFoundException("No submission found for this student and assignment"));
    }

    public InputStream openArtifact(Submission submission) {
        return artifactStorage.open(submission.getArtifact().getStorageKey());
    }

    private Submission resolveRepeat(Submission submission, SubmissionData data, Artifact artifact) {
        if (isSameRequest(submission, data, artifact)) {
            return submission;
        }
        throw new IdempotencyConflictException("Idempotency key is already used for a different request");
    }

    private void deleteAfterFailure(String storageKey, RuntimeException failure) {
        try {
            artifactStorage.delete(storageKey);
        } catch (RuntimeException cleanupFailure) {
            if (cleanupFailure != failure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    private boolean isSameRequest(Submission submission, SubmissionData data, Artifact artifact) {
        return submission.getStudentId().equals(data.studentId())
                && submission.getAssignmentId().equals(data.assignmentId())
                && submission.getArtifact().getChecksum().equals(artifact.getChecksum())
                && submission.getArtifact().getOriginalFilename().equals(artifact.getOriginalFilename());
    }

}
