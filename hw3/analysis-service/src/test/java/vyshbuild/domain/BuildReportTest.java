package vyshbuild.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildReportTest {
    @Test
    void passesWhenAllApplicableRequiredChecksPass() {
        BuildReport report = new BuildReport(UUID.randomUUID(), UUID.randomUUID(), List.of(
                new CheckResult(CheckCode.ARCHIVE_FORMAT, CheckStatus.PASSED, true, "Valid archive"),
                new CheckResult(CheckCode.JAVA_SOURCES, CheckStatus.PASSED, true, "Sources found"),
                new CheckResult(CheckCode.PROJECT_STRUCTURE, CheckStatus.FAILED, false, "Unexpected layout"),
                new CheckResult(CheckCode.MAVEN_CONFIG, CheckStatus.NOT_APPLICABLE, true, "Not a Maven project")
        ));

        assertEquals(BuildStatus.PASSED, report.getStatus());
        assertTrue(report.isSuccessful());
    }

    @Test
    void failsWhenARequiredCheckFails() {
        BuildReport report = new BuildReport(UUID.randomUUID(), UUID.randomUUID(), List.of(
                new CheckResult(CheckCode.ARCHIVE_FORMAT, CheckStatus.PASSED, true, "Valid archive"),
                new CheckResult(CheckCode.JAVA_SOURCES, CheckStatus.FAILED, true, "No sources found")
        ));

        assertEquals(BuildStatus.FAILED, report.getStatus());
        assertFalse(report.isSuccessful());
    }

    @Test
    void failsWhenARequiredCheckIsSkipped() {
        BuildReport report = new BuildReport(UUID.randomUUID(), UUID.randomUUID(), List.of(
                new CheckResult(CheckCode.ARCHIVE_FORMAT, CheckStatus.PASSED, true, "Valid archive"),
                new CheckResult(CheckCode.MAVEN_CONFIG, CheckStatus.SKIPPED, true, "Build system unavailable")
        ));

        assertEquals(BuildStatus.FAILED, report.getStatus());
    }

    @Test
    void rejectsReportsWithoutApplicableRequiredChecks() {
        List<CheckResult> results = List.of(
                new CheckResult(CheckCode.PROJECT_STRUCTURE, CheckStatus.PASSED, false, "Expected layout"),
                new CheckResult(CheckCode.MAVEN_CONFIG, CheckStatus.NOT_APPLICABLE, true, "Not a Maven project")
        );

        assertThrows(IllegalArgumentException.class,
                () -> new BuildReport(UUID.randomUUID(), UUID.randomUUID(), results));
    }
}
