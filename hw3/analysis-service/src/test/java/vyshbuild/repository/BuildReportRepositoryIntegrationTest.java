package vyshbuild.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import vyshbuild.domain.BuildReport;
import vyshbuild.domain.BuildStatus;
import vyshbuild.domain.CheckCode;
import vyshbuild.domain.CheckResult;
import vyshbuild.domain.CheckStatus;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
class BuildReportRepositoryIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    private BuildReportRepository repository;

    @BeforeEach
    void clearReports() {
        repository.deleteAll();
    }

    @Test
    void persistsReportAndReadsResultsInTheirOriginalOrder() {
        UUID id = UUID.randomUUID();
        UUID submissionId = UUID.randomUUID();
        List<CheckResult> results = List.of(
                new CheckResult(CheckCode.JAVA_SOURCES, CheckStatus.PASSED, true, "Sources found"),
                new CheckResult(CheckCode.PROJECT_STRUCTURE, CheckStatus.FAILED, false, "Unexpected layout"),
                new CheckResult(CheckCode.MAVEN_CONFIG, CheckStatus.NOT_APPLICABLE, true, "Not a Maven project")
        );

        repository.save(new BuildReport(id, submissionId, results));

        BuildReport stored = repository.findBySubmissionId(submissionId).orElseThrow();
        assertEquals(id, stored.getId());
        assertEquals(submissionId, stored.getSubmissionId());
        assertEquals(BuildStatus.PASSED, stored.getStatus());
        assertEquals(results, stored.getResults());
    }

    @Test
    void rejectsTwoReportsForTheSameSubmission() {
        UUID submissionId = UUID.randomUUID();
        List<CheckResult> results = List.of(
                new CheckResult(CheckCode.ARCHIVE_FORMAT, CheckStatus.PASSED, true, "Valid archive")
        );
        BuildReport first = new BuildReport(UUID.randomUUID(), submissionId, results);
        BuildReport duplicate = new BuildReport(UUID.randomUUID(), submissionId, results);
        repository.save(first);

        assertThrows(DataIntegrityViolationException.class, () -> repository.saveAndFlush(duplicate));

        assertEquals(first.getId(), repository.findBySubmissionId(submissionId).orElseThrow().getId());
    }
}
