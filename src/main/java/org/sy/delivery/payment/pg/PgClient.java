package org.sy.delivery.payment.pg;

public interface PgClient {
    PgResult approve(Long orderId, int amount);
}
