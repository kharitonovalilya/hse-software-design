package vyshmarket.payments.application.exception;

public class ConcurrentPaymentException extends RuntimeException {

    public ConcurrentPaymentException(String message) {
        super(message);
    }

}
