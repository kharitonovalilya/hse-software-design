package vyshbuild.analysis;

import org.springframework.stereotype.Component;
import vyshbuild.domain.BuildReport;
import vyshbuild.domain.CheckResult;
import vyshbuild.exception.InvalidArchiveException;

import java.io.InputStream;
import java.util.List;
import java.util.UUID;

@Component
public class BuildAnalyzer {
    private final ArchiveReader archiveReader;
    private final ValidationPipeline pipeline;

    public BuildAnalyzer(ArchiveReader archiveReader, ValidationPipeline pipeline) {
        this.archiveReader = archiveReader;
        this.pipeline = pipeline;
    }

    public BuildReport analyze(UUID submissionId, InputStream content) {
        List<CheckResult> results = analyzeArchive(content);
        return new BuildReport(UUID.randomUUID(), submissionId, results);
    }

    private List<CheckResult> analyzeArchive(InputStream content) {
        ProjectContext context;
        try {
            context = archiveReader.read(content);
        } catch (InvalidArchiveException exception) {
            return pipeline.handleInvalidArchive(exception);
        }
        return pipeline.validate(context);
    }
}
