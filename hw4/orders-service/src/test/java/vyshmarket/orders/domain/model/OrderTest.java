package vyshmarket.orders.domain.model;

import org.junit.jupiter.api.Test;
import vyshmarket.orders.domain.exception.InvalidOrderTransitionException;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTest {

    @Test
    void createsNewOrderAndCompletesItIdempotently() {
        Order order = Order.create(UUID.randomUUID(), new Price(BigDecimal.TEN), "Наушники");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.NEW);

        order.complete();
        order.complete();

        assertThat(order.getStatus()).isEqualTo(OrderStatus.FINISHED);
        assertThatThrownBy(order::cancel).isInstanceOf(InvalidOrderTransitionException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.FINISHED);
    }

    @Test
    void cancelsIdempotentlyAndRejectsLateSuccess() {
        Order order = Order.create(UUID.randomUUID(), new Price(BigDecimal.ZERO), "Закладка");
        order.cancel();
        order.cancel();

        assertThatThrownBy(order::complete).isInstanceOf(InvalidOrderTransitionException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void rejectsBlankDescription() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Order.create(UUID.randomUUID(), new Price(BigDecimal.ONE), "   "));
    }

}
