package vyshmarket.payments.application.port.out;

public interface MessagePublisher {

    void send(Outbox.Message message);

}
