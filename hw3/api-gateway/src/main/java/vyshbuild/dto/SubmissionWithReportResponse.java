package vyshbuild.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

public record SubmissionWithReportResponse(
        SubmissionResponse submission,
        @Schema(description = "Null until analysis is available.")
        @Nullable BuildReportResponse report
) {
}
