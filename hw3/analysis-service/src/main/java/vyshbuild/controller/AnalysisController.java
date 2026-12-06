package vyshbuild.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import vyshbuild.dto.BuildReportResponse;
import vyshbuild.service.AnalysisService;

import java.util.List;
import java.util.UUID;

@RestController
public class AnalysisController {
    private final AnalysisService analysisService;

    public AnalysisController(AnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @PutMapping("/submissions/{submissionId}/report")
    public BuildReportResponse createReport(@PathVariable("submissionId") UUID submissionId) {
        return BuildReportResponse.from(analysisService.createReport(submissionId));
    }

    @GetMapping("/submissions/{submissionId}/report")
    public BuildReportResponse getReport(@PathVariable("submissionId") UUID submissionId) {
        return BuildReportResponse.from(analysisService.getReport(submissionId));
    }

    @PostMapping("/reports/batch")
    public List<BuildReportResponse> getReports(@RequestBody List<UUID> submissionIds) {
        for (UUID submissionId : submissionIds) {
            if (submissionId == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Submission IDs must not be null");
            }
        }
        return analysisService.getReports(submissionIds).stream().map(BuildReportResponse::from).toList();
    }
}
