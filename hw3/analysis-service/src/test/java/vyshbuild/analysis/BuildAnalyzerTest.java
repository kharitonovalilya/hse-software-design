package vyshbuild.analysis;

import org.junit.jupiter.api.Test;
import vyshbuild.analysis.check.BuildSystemCheck;
import vyshbuild.analysis.check.JavaSourcesCheck;
import vyshbuild.analysis.check.MavenConfigCheck;
import vyshbuild.analysis.check.ProjectStructureCheck;
import vyshbuild.domain.BuildReport;
import vyshbuild.domain.BuildStatus;
import vyshbuild.domain.CheckCode;
import vyshbuild.domain.CheckResult;
import vyshbuild.domain.CheckStatus;
import vyshbuild.exception.ArtifactReadException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildAnalyzerTest {
    private static final String JAVA_SOURCE = "class App {}";
    private static final String MAVEN_SOURCE_PATH = "src/main/java/App.java";
    private static final String POM = """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
                <modelVersion>4.0.0</modelVersion>
                <groupId>example</groupId>
                <artifactId>app</artifactId>
                <version>1.0</version>
            </project>
            """;
    private static final String POM_WITH_PARENT = """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
                <modelVersion>4.0.0</modelVersion>
                <parent>
                    <groupId>example</groupId>
                    <artifactId>parent</artifactId>
                    <version>1.0</version>
                </parent>
                <artifactId>app</artifactId>
            </project>
            """;

    private final BuildAnalyzer analyzer = new BuildAnalyzer(new ArchiveReader(), new ValidationPipeline(List.of(
            new JavaSourcesCheck(),
            new BuildSystemCheck(),
            new MavenConfigCheck(),
            new ProjectStructureCheck()
    )));

    @Test
    void passesPlainJavaWithNonEmptySources() throws IOException {
        BuildReport report = analyzeArchive(Map.of("App.java", JAVA_SOURCE));

        assertEquals(BuildStatus.PASSED, report.getStatus());
        assertCheck(report, CheckCode.JAVA_SOURCES, CheckStatus.PASSED);
        assertCheck(report, CheckCode.BUILD_SYSTEM, CheckStatus.FAILED);
        assertCheck(report, CheckCode.MAVEN_CONFIG, CheckStatus.NOT_APPLICABLE);
        assertCheck(report, CheckCode.PROJECT_STRUCTURE, CheckStatus.NOT_APPLICABLE);
    }

    @Test
    void passesMavenProjectWithValidPomAndStandardLayout() throws IOException {
        BuildReport report = analyzeArchive(Map.of("pom.xml", POM, MAVEN_SOURCE_PATH, JAVA_SOURCE));

        assertEquals(BuildStatus.PASSED, report.getStatus());
        assertEquals(List.of(CheckCode.ARCHIVE_FORMAT, CheckCode.JAVA_SOURCES, CheckCode.BUILD_SYSTEM,
                CheckCode.MAVEN_CONFIG, CheckCode.PROJECT_STRUCTURE),
                report.getResults().stream().map(CheckResult::getCode).toList());
        for (CheckResult result : report.getResults()) {
            assertEquals(CheckStatus.PASSED, result.getStatus(), result.getCode().name());
        }
    }

    @Test
    void recognizesMavenProjectInsideOneOuterDirectory() throws IOException {
        BuildReport report = analyzeArchive(Map.of(
                "project/pom.xml", POM, "project/" + MAVEN_SOURCE_PATH, JAVA_SOURCE
        ));

        assertEquals(BuildStatus.PASSED, report.getStatus());
        assertCheck(report, CheckCode.BUILD_SYSTEM, CheckStatus.PASSED);
        assertCheck(report, CheckCode.MAVEN_CONFIG, CheckStatus.PASSED);
        assertCheck(report, CheckCode.PROJECT_STRUCTURE, CheckStatus.PASSED);
    }

    @Test
    void rejectsPomWithBlankArtifactId() throws IOException {
        String pom = POM.replace("<artifactId>app</artifactId>", "<artifactId>   </artifactId>");
        BuildReport report = analyzeArchive(Map.of("pom.xml", pom, MAVEN_SOURCE_PATH, JAVA_SOURCE));

        assertEquals(BuildStatus.FAILED, report.getStatus());
        assertCheck(report, CheckCode.MAVEN_CONFIG, CheckStatus.FAILED);
    }

    @Test
    void acceptsPomWithGroupIdAndVersionInheritedFromParent() throws IOException {
        BuildReport report = analyzeArchive(Map.of("pom.xml", POM_WITH_PARENT, MAVEN_SOURCE_PATH, JAVA_SOURCE));

        assertEquals(BuildStatus.PASSED, report.getStatus());
        assertCheck(report, CheckCode.MAVEN_CONFIG, CheckStatus.PASSED);
    }

    @Test
    void reportsBothMissingJavaSourcesAndMalformedPom() throws IOException {
        BuildReport report = analyzeArchive(Map.of("pom.xml", "<project>", MAVEN_SOURCE_PATH, ""));

        assertEquals(BuildStatus.FAILED, report.getStatus());
        assertCheck(report, CheckCode.JAVA_SOURCES, CheckStatus.FAILED);
        assertCheck(report, CheckCode.MAVEN_CONFIG, CheckStatus.FAILED);
        assertCheck(report, CheckCode.PROJECT_STRUCTURE, CheckStatus.FAILED);
    }

    @Test
    void skipsProjectChecksWhenInputIsNotAZip() {
        BuildReport report = analyzer.analyze(UUID.randomUUID(),
                new ByteArrayInputStream("not a ZIP".getBytes(StandardCharsets.UTF_8)));

        assertEquals(BuildStatus.FAILED, report.getStatus());
        assertEquals(5, report.getResults().size());
        assertCheck(report, CheckCode.ARCHIVE_FORMAT, CheckStatus.FAILED);
        assertCheck(report, CheckCode.JAVA_SOURCES, CheckStatus.SKIPPED);
        assertCheck(report, CheckCode.BUILD_SYSTEM, CheckStatus.SKIPPED);
        assertCheck(report, CheckCode.MAVEN_CONFIG, CheckStatus.SKIPPED);
        assertCheck(report, CheckCode.PROJECT_STRUCTURE, CheckStatus.SKIPPED);
    }

    @Test
    void failsArchiveWhenEntryLimitIsExceeded() throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (int i = 0; i < 5_001; i++) {
                zip.putNextEntry(new ZipEntry("folder-" + i + "/"));
                zip.closeEntry();
            }
        }

        BuildReport report = analyzer.analyze(UUID.randomUUID(), new ByteArrayInputStream(bytes.toByteArray()));

        assertEquals(BuildStatus.FAILED, report.getStatus());
        assertCheck(report, CheckCode.ARCHIVE_FORMAT, CheckStatus.FAILED);
        assertCheck(report, CheckCode.JAVA_SOURCES, CheckStatus.SKIPPED);
        assertTrue(report.getResults().getFirst().getMessage().contains("5000"));
    }

    @Test
    void rejectsPomWithDoctypeDeclaringAnExternalDtd() throws IOException {
        String pomWithDoctype = "<!DOCTYPE project SYSTEM \"https://example.invalid/project.dtd\">\n" + POM;

        BuildReport report = analyzeArchive(Map.of("pom.xml", pomWithDoctype, MAVEN_SOURCE_PATH, JAVA_SOURCE));

        assertEquals(BuildStatus.FAILED, report.getStatus());
        assertCheck(report, CheckCode.ARCHIVE_FORMAT, CheckStatus.PASSED);
        assertCheck(report, CheckCode.JAVA_SOURCES, CheckStatus.PASSED);
        assertCheck(report, CheckCode.MAVEN_CONFIG, CheckStatus.FAILED);
    }

    @Test
    void propagatesTechnicalFailureFromTheInputStream() {
        var readFailure = new EOFException("Artifact transport disconnected");
        InputStream input = new InputStream() {
            @Override
            public int read() throws IOException {
                throw readFailure;
            }
        };

        ArtifactReadException failure = assertThrows(ArtifactReadException.class,
                () -> analyzer.analyze(UUID.randomUUID(), input));

        assertSame(readFailure, failure.getCause());
    }

    private BuildReport analyzeArchive(Map<String, String> files) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (var file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return analyzer.analyze(UUID.randomUUID(), new ByteArrayInputStream(bytes.toByteArray()));
    }

    private void assertCheck(BuildReport report, CheckCode code, CheckStatus status) {
        CheckResult result = report.getResults().stream()
                .filter(check -> check.getCode() == code)
                .findFirst()
                .orElseThrow();
        assertEquals(status, result.getStatus(), code.name());
    }
}
