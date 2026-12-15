package org.sy.delivery.payment.pg;

public record PgResult(boolean success, String pgTransactionId) {
}
