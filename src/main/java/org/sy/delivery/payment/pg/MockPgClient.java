package org.sy.delivery.payment.pg;

import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class MockPgClient implements PgClient {

    @Override
    public PgResult approve(Long orderId, int amount) {
        return new PgResult(true, "mock_" + UUID.randomUUID());
    }
}
