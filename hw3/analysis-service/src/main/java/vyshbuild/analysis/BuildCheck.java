package vyshbuild.analysis;

import vyshbuild.domain.CheckCode;

public interface BuildCheck {
    CheckCode getCode();

    boolean isRequired();

    default boolean isApplicable(ProjectContext context) {
        return true;
    }

    CheckOutcome check(ProjectContext context);
}
