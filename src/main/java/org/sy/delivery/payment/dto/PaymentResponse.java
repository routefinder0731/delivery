package org.sy.delivery.payment.dto;

import org.sy.delivery.payment.domain.Payment;
import org.sy.delivery.payment.domain.PaymentStatus;

public record PaymentResponse(
        Long paymentId,
        Long orderId,
        int amount,
        PaymentStatus status
) {
    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(payment.getId(), payment.getOrderId(), payment.getAmount(), payment.getStatus());
    }
}
