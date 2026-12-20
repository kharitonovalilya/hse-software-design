package vyshmarket.orders.application.port.in;

public interface PublishOutbox {

    boolean publishNext();

}
