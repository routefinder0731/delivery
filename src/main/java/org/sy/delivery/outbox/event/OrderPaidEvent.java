package org.sy.delivery.outbox.event;

public record OrderPaidEvent(
        Long orderId,
        Long storeId,
        Long userId,
        int amount
) {

}
