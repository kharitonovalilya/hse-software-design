package vyshmarket.payments.application.port.out;

import java.util.UUID;

public interface Inbox {

    boolean register(UUID eventId);

}
