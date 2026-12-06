package vyshbuild.exception;

import org.springframework.web.client.RestClientException;

import java.util.UUID;

public class AnalysisIncompleteException extends RuntimeException {
    private final UUID submissionId;

    public AnalysisIncompleteException(UUID submissionId, RestClientException cause) {
        super("Analysis completion could not be confirmed", cause);
        this.submissionId = submissionId;
    }

    public UUID getSubmissionId() {
        return submissionId;
    }
}
