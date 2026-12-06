package vyshbuild.exception;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(SubmissionNotFoundException.class)
    public ProblemDetail handleSubmissionNotFound() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Submission not found");
    }

    @ExceptionHandler(BuildReportNotFoundException.class)
    public ProblemDetail handleReportNotFound() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Build report not found");
    }

    @ExceptionHandler({SubmissionServiceException.class, ArtifactReadException.class})
    public ProblemDetail handleArtifactAccessFailure() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, "Could not read the submission artifact");
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    public ProblemDetail handlePersistenceFailure() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "The request could not be completed");
    }
}
