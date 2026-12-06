package vyshbuild.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import vyshbuild.domain.BuildReport;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BuildReportRepository extends JpaRepository<BuildReport, UUID> {
    Optional<BuildReport> findBySubmissionId(UUID submissionId);

    List<BuildReport> findAllBySubmissionIdIn(Collection<UUID> submissionIds);
}
