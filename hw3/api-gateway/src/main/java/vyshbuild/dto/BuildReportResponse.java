package vyshbuild.dto;

import java.util.List;
import java.util.UUID;

public record BuildReportResponse(UUID id, UUID submissionId, String status, boolean successful,
                                  List<CheckResultResponse> results) {
}
