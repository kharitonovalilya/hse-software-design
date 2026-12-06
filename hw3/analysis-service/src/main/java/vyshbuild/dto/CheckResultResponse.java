package vyshbuild.dto;

import vyshbuild.domain.CheckCode;
import vyshbuild.domain.CheckResult;
import vyshbuild.domain.CheckStatus;

public record CheckResultResponse(CheckCode code, CheckStatus status, boolean required, String message) {
    public static CheckResultResponse from(CheckResult result) {
        return new CheckResultResponse(result.getCode(), result.getStatus(), result.isRequired(), result.getMessage());
    }
}
