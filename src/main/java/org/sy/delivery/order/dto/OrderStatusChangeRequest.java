package org.sy.delivery.order.dto;

import jakarta.validation.constraints.NotNull;
import org.sy.delivery.order.domain.OrderStatus;

public record OrderStatusChangeRequest(
        @NotNull OrderStatus status
) {
}
