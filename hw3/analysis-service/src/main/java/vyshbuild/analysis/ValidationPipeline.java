package vyshbuild.analysis;

import org.springframework.stereotype.Component;
import vyshbuild.domain.CheckCode;
import vyshbuild.domain.CheckResult;
import vyshbuild.domain.CheckStatus;
import vyshbuild.exception.InvalidArchiveException;

import java.util.ArrayList;
import java.util.List;

@Component
public class ValidationPipeline {
    private final List<BuildCheck> checks;

    public ValidationPipeline(List<BuildCheck> checks) {
        this.checks = List.copyOf(checks);
    }

    public List<CheckResult> validate(ProjectContext context) {
        List<CheckResult> results = new ArrayList<>();
        results.add(new CheckResult(CheckCode.ARCHIVE_FORMAT, CheckStatus.PASSED, true, "ZIP archive read successfully"));

        for (BuildCheck check : checks) {
            CheckCode code = check.getCode();
            if (!check.isApplicable(context)) {
                results.add(new CheckResult(code, CheckStatus.NOT_APPLICABLE, check.isRequired(),
                        "Check is not applicable to this project"));
            } else {
                CheckOutcome outcome = check.check(context);
                results.add(new CheckResult(code, outcome.status(), check.isRequired(), outcome.message()));
            }
        }
        return results;
    }

    public List<CheckResult> handleInvalidArchive(InvalidArchiveException exception) {
        List<CheckResult> results = new ArrayList<>();
        results.add(new CheckResult(CheckCode.ARCHIVE_FORMAT, CheckStatus.FAILED, true, exception.getMessage()));
        for (BuildCheck check : checks) {
            results.add(new CheckResult(check.getCode(), CheckStatus.SKIPPED, check.isRequired(),
                    "The ZIP archive could not be read"));
        }
        return results;
    }
}
