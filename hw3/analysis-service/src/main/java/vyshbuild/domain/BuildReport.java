package vyshbuild.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "build_reports")
public class BuildReport {
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "submission_id", nullable = false, unique = true)
    private UUID submissionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private BuildStatus status;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "check_results", joinColumns = @JoinColumn(name = "report_id", nullable = false))
    @OrderColumn(name = "check_order", nullable = false)
    private List<CheckResult> results;

    public BuildReport(UUID id, UUID submissionId, List<CheckResult> results) {
        this.id = Objects.requireNonNull(id, "id");
        this.submissionId = Objects.requireNonNull(submissionId, "submissionId");
        this.results = new ArrayList<>(Objects.requireNonNull(results, "results"));
        if (this.results.isEmpty() || this.results.contains(null)) {
            throw new IllegalArgumentException("results must be non-empty and contain no null elements");
        }
        this.status = calculateStatus();
    }

    public List<CheckResult> getResults() {
        return Collections.unmodifiableList(results);
    }

    public boolean isSuccessful() {
        return status == BuildStatus.PASSED;
    }

    private BuildStatus calculateStatus() {
        boolean hasApplicableRequiredCheck = false;
        for (CheckResult result : results) {
            if (!result.isRequired() || result.getStatus() == CheckStatus.NOT_APPLICABLE) {
                continue;
            }
            if (result.getStatus() == CheckStatus.FAILED || result.getStatus() == CheckStatus.SKIPPED) {
                return BuildStatus.FAILED;
            }
            hasApplicableRequiredCheck = true;
        }
        if (!hasApplicableRequiredCheck) {
            throw new IllegalArgumentException("At least one applicable required check is needed");
        }
        return BuildStatus.PASSED;
    }
}
