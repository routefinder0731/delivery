package org.sy.delivery.payment.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.sy.delivery.common.BusinessException;
import org.sy.delivery.common.ErrorCode;
import org.sy.delivery.common.id.SnowflakeIdGenerator;
import org.sy.delivery.order.domain.Order;
import org.sy.delivery.order.domain.OrderRepository;
import org.sy.delivery.payment.domain.Payment;
import org.sy.delivery.payment.domain.PaymentRepository;
import org.sy.delivery.payment.dto.PaymentResponse;
import org.sy.delivery.payment.pg.PgClient;
import org.sy.delivery.payment.pg.PgResult;

import java.util.Optional;


@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final PgClient pgClient;
    private final SnowflakeIdGenerator idGenerator;

    @Transactional
    public PaymentResponse pay(Long userId, Long orderId, String idempotencyKey) {

        // 1. 이 키로 이미 결제했으면
        // - 같은 주문 -> 그 결과를 그대로 반환 (PG 다시 안 부름)
        // - 다른 주문 -> ErrorCode.IDEMPOTENCY_KEY_MISMATCH 예외
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            if (existing.get().getOrderId().equals(orderId)) {
                return PaymentResponse.from(existing.get());
            } else {
                throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_MISMATCH);
            }
        }

        // 2. 내 주문을 락 걸고 조회 (없으면 ORDER_NOT_FOUND)
        Order order = orderRepository.findByIdAndUserIdForUpdate(orderId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));

        // 3. 결제 대기 상태인지 확인
        order.checkPayable();

        // 4. PG 승인 요청
        PgResult result = pgClient.approve(orderId, order.getPaymentAmount());

        // 5. 실패면 → Payment.failed(...) 저장 후 PAYMENT_FAILED 예외
        //    성공이면 → Payment.approved(...) 저장, order.markPaid()
        if (!result.success()) {
            // TODO: 실패 기록 저장 구현 필요
            //Payment.failed(userId, orderId, idempotencyKey, order.getPaymentAmount());
            throw new BusinessException(ErrorCode.PAYMENT_FAILED);
        }
        Payment payment = Payment.approved(idGenerator.nextId(), orderId, idempotencyKey, order.getPaymentAmount(), result.pgTransactionId());
        paymentRepository.save(payment);
        order.markPaid();

        // 6. 저장한 결제로 응답
        return PaymentResponse.from(payment);
    }
}
