package vyshbuild.dto;

import vyshbuild.domain.BuildReport;
import vyshbuild.domain.BuildStatus;

import java.util.List;
import java.util.UUID;

public record BuildReportResponse(
        UUID id,
        UUID submissionId,
        BuildStatus status,
        boolean successful,
        List<CheckResultResponse> results
) {
    public static BuildReportResponse from(BuildReport report) {
        return new BuildReportResponse(
                report.getId(),
                report.getSubmissionId(),
                report.getStatus(),
                report.isSuccessful(),
                report.getResults().stream().map(CheckResultResponse::from).toList()
        );
    }
}
