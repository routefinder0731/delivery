package org.sy.delivery.payment.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.sy.delivery.auth.jwt.AuthUser;
import org.sy.delivery.payment.dto.PaymentResponse;
import org.sy.delivery.payment.service.PaymentService;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/orders/{orderId}/payments")
public class PaymentController {

    private final PaymentService paymentService;

    // 주문을 결제한다 (같은 Idempotency-Key로 다시 오면 처음 결과를 그대로 반환)
    @PostMapping
    public PaymentResponse pay(@AuthenticationPrincipal AuthUser authUser,
                                  @PathVariable Long orderId,
                                  @RequestHeader("Idempotency-Key") String idempotencyKey) {
        return paymentService.pay(authUser.userId(), orderId, idempotencyKey);
    }
}
