package vyshmarket.orders.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateOrderRequest(@NotNull @PositiveOrZero BigDecimal amount,
                                 @NotBlank @Size(max = 500) String description) {
}
