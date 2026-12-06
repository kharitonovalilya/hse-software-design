package vyshbuild.exception;

public class SubmissionServiceException extends RuntimeException {
    public SubmissionServiceException(String message) {
        super(message);
    }

    public SubmissionServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
