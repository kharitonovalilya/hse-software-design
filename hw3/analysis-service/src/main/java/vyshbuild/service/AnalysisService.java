package vyshbuild.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vyshbuild.analysis.BuildAnalyzer;
import vyshbuild.client.SubmissionClient;
import vyshbuild.domain.BuildReport;
import vyshbuild.exception.BuildReportNotFoundException;
import vyshbuild.repository.BuildReportRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class AnalysisService {
    private final BuildReportRepository repository;
    private final SubmissionClient submissionClient;
    private final BuildAnalyzer buildAnalyzer;

    public AnalysisService(BuildReportRepository repository, SubmissionClient submissionClient,
                           BuildAnalyzer buildAnalyzer) {
        this.repository = repository;
        this.submissionClient = submissionClient;
        this.buildAnalyzer = buildAnalyzer;
    }

    @Transactional(propagation = Propagation.NEVER)
    public BuildReport createReport(UUID submissionId) {
        Optional<BuildReport> existing = repository.findBySubmissionId(submissionId);
        if (existing.isPresent()) {
            return existing.get();
        }

        BuildReport report = submissionClient.withArtifact(
                submissionId, content -> buildAnalyzer.analyze(submissionId, content)
        );
        try {
            return repository.save(report);
        } catch (DataIntegrityViolationException exception) {
            return repository.findBySubmissionId(submissionId).orElseThrow(() -> exception);
        }
    }

    public BuildReport getReport(UUID submissionId) {
        return repository.findBySubmissionId(submissionId)
                .orElseThrow(() -> new BuildReportNotFoundException("Build report not found"));
    }

    public List<BuildReport> getReports(Collection<UUID> submissionIds) {
        if (submissionIds.isEmpty()) {
            return List.of();
        }
        return repository.findAllBySubmissionIdIn(submissionIds);
    }
}
