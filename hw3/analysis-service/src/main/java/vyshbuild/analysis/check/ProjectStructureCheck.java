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
@Order(4)
public class ProjectStructureCheck implements BuildCheck {
    @Override
    public CheckCode getCode() {
        return CheckCode.PROJECT_STRUCTURE;
    }

    @Override
    public boolean isRequired() {
        return false;
    }

    @Override
    public boolean isApplicable(ProjectContext context) {
        return context.isMavenProject();
    }

    @Override
    public CheckOutcome check(ProjectContext context) {
        for (ProjectFile file : context.files()) {
            if (file.path().startsWith("src/main/java/") && file.path().endsWith(".java") && file.size() > 0) {
                return new CheckOutcome(CheckStatus.PASSED, "Non-empty Java sources found under src/main/java");
            }
        }
        return new CheckOutcome(CheckStatus.FAILED, "No non-empty Java sources under src/main/java");
    }
}
