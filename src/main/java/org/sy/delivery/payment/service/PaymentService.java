package org.sy.delivery.payment.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.sy.delivery.common.BusinessException;
import org.sy.delivery.common.ErrorCode;
import org.sy.delivery.common.id.SnowflakeIdGenerator;
import org.sy.delivery.order.domain.Order;
import org.sy.delivery.order.domain.OrderRepository;
import org.sy.delivery.outbox.domain.OutboxEventType;
import org.sy.delivery.outbox.event.OrderPaidEvent;
import org.sy.delivery.outbox.service.OutboxService;
import org.sy.delivery.payment.domain.Payment;
import org.sy.delivery.payment.domain.PaymentRepository;
import org.sy.delivery.payment.dto.PaymentResponse;
import org.sy.delivery.payment.pg.PgClient;
import org.sy.delivery.payment.pg.PgResult;

import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final PgClient pgClient;
    private final SnowflakeIdGenerator idGenerator;
    private final OutboxService outboxService;

    @Transactional
    public PaymentResponse pay(Long userId, Long orderId, String idempotencyKey) {

        // 1. 내 주문을 락 걸고 조회 (없으면 ORDER_NOT_FOUND)
        Order order = orderRepository.findByIdAndUserIdForUpdate(orderId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));

        // 2. 락을 얻은 뒤에 키 확인 (먼저 끝난 요청의 결제가 보인다)
        //    - 같은 주문 → 그 결과 반환 / 다른 주문 → IDEMPOTENCY_KEY_MISMATCH
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            if (existing.get().getOrderId().equals(orderId)) {
                return PaymentResponse.from(existing.get());
            } else {
                throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_MISMATCH);
            }
        }

        // 3. 결제 대기 상태인지 확인
        order.checkPayable();

        // 4. PG 승인 요청
        PgResult result = pgClient.approve(orderId, order.getPaymentAmount());

        // 5. 실패면 ->  FAILED 기록 저장 후 반환 (주문은 결제 대기 유지)
        //    성공이면 -> Payment.approved(...) 저장, order.markPaid()
        if (!result.success()) {
            // 실패 기록을 남기고, 주문은 결제 대기 그대로 둔다.(다른 키로 재시도 가능)
            Payment failed = Payment.failed(idGenerator.nextId(), orderId, idempotencyKey, order.getPaymentAmount());
            paymentRepository.save(failed);

            log.warn("결제 실패: orderId={}, key={}", orderId, idempotencyKey);

            return PaymentResponse.from(failed);
        }
        Payment payment = Payment.approved(idGenerator.nextId(), orderId, idempotencyKey, order.getPaymentAmount(), result.pgTransactionId());
        paymentRepository.save(payment);
        order.markPaid();

        // 6. 결제 완료 이벤트를 outbox에 저장 (결제와 같은 트랜잭션)
        OrderPaidEvent event = new OrderPaidEvent(
                order.getId(),
                order.getStoreId(),
                order.getUserId(),
                payment.getAmount()
        );
        outboxService.append(order.getId(), OutboxEventType.ORDER_PAID, event);

        log.info("결제 승인: orderId={}, paymentId={}, amount={}", orderId, payment.getId(), payment.getAmount());

        // 7. 저장한 결제로 응답
        return PaymentResponse.from(payment);
    }
}
