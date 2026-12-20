package vyshmarket.payments.application.exception;

public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException() {
        super("Idempotency key is already used for a different request");
    }

}
