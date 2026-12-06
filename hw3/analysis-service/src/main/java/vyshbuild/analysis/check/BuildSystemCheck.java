package vyshbuild.analysis.check;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import vyshbuild.analysis.BuildCheck;
import vyshbuild.analysis.CheckOutcome;
import vyshbuild.analysis.ProjectContext;
import vyshbuild.domain.CheckCode;
import vyshbuild.domain.CheckStatus;

@Component
@Order(2)
public class BuildSystemCheck implements BuildCheck {
    @Override
    public CheckCode getCode() {
        return CheckCode.BUILD_SYSTEM;
    }

    @Override
    public boolean isRequired() {
        return false;
    }

    @Override
    public CheckOutcome check(ProjectContext context) {
        if (context.isMavenProject()) {
            return new CheckOutcome(CheckStatus.PASSED, "Root pom.xml found");
        }
        return new CheckOutcome(CheckStatus.FAILED, "No root pom.xml found");
    }
}
