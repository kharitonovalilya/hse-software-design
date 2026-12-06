package vyshbuild.analysis;

import vyshbuild.domain.CheckStatus;

public record CheckOutcome(CheckStatus status, String message) {
}
