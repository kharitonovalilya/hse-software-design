package vyshbuild.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import vyshbuild.service.UpstreamRetry;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(AnalysisIncompleteException.class)
    public ProblemDetail handleIncompleteAnalysis(AnalysisIncompleteException exception) {
        HttpStatus status = upstreamStatus((RestClientException) exception.getCause());
        if (status != HttpStatus.SERVICE_UNAVAILABLE && status != HttpStatus.GATEWAY_TIMEOUT) {
            status = HttpStatus.BAD_GATEWAY;
        }
        String detail = status == HttpStatus.GATEWAY_TIMEOUT
                ? "Submission saved, but analysis completion could not be confirmed."
                : "Submission saved, but analysis could not be completed.";
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("submissionId", exception.getSubmissionId());
        problem.setProperty("retryMethod", "PUT");
        problem.setProperty("retryPath", "/submissions/" + exception.getSubmissionId() + "/report");
        return problem;
    }

    @ExceptionHandler(RestClientException.class)
    public ProblemDetail handleUpstreamFailure(RestClientException failure, HttpServletRequest request) {
        HttpStatus status = upstreamStatus(failure);
        String detail = switch (status) {
            case BAD_REQUEST -> "The downstream service rejected the request.";
            case NOT_FOUND -> "The requested submission or report was not found.";
            case CONFLICT -> "The idempotency key was already used for a different request.";
            case SERVICE_UNAVAILABLE -> "The downstream service is unavailable.";
            case GATEWAY_TIMEOUT -> "The downstream service did not respond in time.";
            default -> "The downstream service returned an unexpected response.";
        };
        if ("POST".equals(request.getMethod()) && (status == HttpStatus.BAD_GATEWAY
                || status == HttpStatus.SERVICE_UNAVAILABLE || status == HttpStatus.GATEWAY_TIMEOUT)) {
            detail = "Submission creation could not be confirmed. Retry the original POST with the same Idempotency-Key.";
        }
        return ProblemDetail.forStatusAndDetail(status, detail);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleInternalFailure(Exception failure, HttpServletResponse response) throws Exception {
        if (response.isCommitted()) {
            throw failure;
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "The request could not be completed.");
    }

    private HttpStatus upstreamStatus(RestClientException failure) {
        if (failure instanceof RestClientResponseException response) {
            return switch (response.getStatusCode().value()) {
                case 400 -> HttpStatus.BAD_REQUEST;
                case 404 -> HttpStatus.NOT_FOUND;
                case 409 -> HttpStatus.CONFLICT;
                case 503 -> HttpStatus.SERVICE_UNAVAILABLE;
                case 504 -> HttpStatus.GATEWAY_TIMEOUT;
                default -> HttpStatus.BAD_GATEWAY;
            };
        }
        Throwable cause = failure.getMostSpecificCause();
        if (cause instanceof SocketTimeoutException || cause instanceof HttpTimeoutException) {
            return HttpStatus.GATEWAY_TIMEOUT;
        }
        return UpstreamRetry.isNetworkFailure(failure) ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY;
    }
}
