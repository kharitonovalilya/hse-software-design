package vyshbuild.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

public record AssignmentStatisticsResponse(
        Long assignmentId,
        long totalSubmissions,
        long totalStudents,
        long passedSubmissions,
        long failedSubmissions,
        long notAnalyzedSubmissions,
        long successfulStudents,
        @Schema(minimum = "0", maximum = "1",
                description = "Share of analyzed submissions that passed, or null when none have been analyzed.")
        @Nullable Double successRate
) {
}
