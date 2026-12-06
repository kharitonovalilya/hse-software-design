package vyshbuild.analysis.check;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import vyshbuild.analysis.BuildCheck;
import vyshbuild.analysis.CheckOutcome;
import vyshbuild.analysis.ProjectContext;
import vyshbuild.analysis.ProjectFile;
import vyshbuild.domain.CheckCode;
import vyshbuild.domain.CheckStatus;

@Component
@Order(1)
public class JavaSourcesCheck implements BuildCheck {
    @Override
    public CheckCode getCode() {
        return CheckCode.JAVA_SOURCES;
    }

    @Override
    public boolean isRequired() {
        return true;
    }

    @Override
    public CheckOutcome check(ProjectContext context) {
        for (ProjectFile file : context.files()) {
            if (file.path().endsWith(".java") && file.size() > 0) {
                return new CheckOutcome(CheckStatus.PASSED, "Non-empty Java sources found");
            }
        }
        return new CheckOutcome(CheckStatus.FAILED, "No non-empty Java sources found");
    }
}
