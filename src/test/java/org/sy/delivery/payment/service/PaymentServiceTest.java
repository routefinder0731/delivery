package org.sy.delivery.payment.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.sy.delivery.common.BusinessException;
import org.sy.delivery.common.ErrorCode;
import org.sy.delivery.common.id.SnowflakeIdGenerator;
import org.sy.delivery.order.domain.Order;
import org.sy.delivery.order.domain.OrderRepository;
import org.sy.delivery.order.domain.OrderStatus;
import org.sy.delivery.outbox.domain.OutboxEvent;
import org.sy.delivery.outbox.domain.OutboxEventRepository;
import org.sy.delivery.outbox.domain.OutboxEventType;
import org.sy.delivery.outbox.domain.OutboxStatus;
import org.sy.delivery.outbox.service.OutboxService;
import org.sy.delivery.payment.domain.PaymentRepository;
import org.sy.delivery.payment.domain.PaymentStatus;
import org.sy.delivery.payment.dto.PaymentResponse;
import org.sy.delivery.support.IntegrationTestSupport;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class PaymentServiceTest extends IntegrationTestSupport {

    @Autowired
    PaymentRepository paymentRepository;

    @Autowired
    OrderRepository orderRepository;

    @Autowired
    SnowflakeIdGenerator idGenerator;

    @Autowired
    PaymentService paymentService;

    @Autowired
    OutboxService outboxService;

    @Autowired
    OutboxEventRepository outboxEventRepository;

    Long orderId;
    Long userId;

    @AfterEach
    void cleanUp() {
        paymentRepository.deleteAllInBatch();
        orderRepository.deleteAllInBatch();
        outboxEventRepository.deleteAllInBatch();
    }

    @BeforeEach
    void setUp() {
        Order order = new Order(idGenerator.nextId(), 1L, 1L, 18000, 3000, "서울시 강남구", "1168010100");
        orderRepository.save(order);
        orderId = order.getId();
        userId = order.getUserId();
    }

    @Test
    @DisplayName("결제에 성공하면 승인 결제가 저장되고 주문이 ORDERED가 된다")
    void paidSuccess() {
        // given
        // @BeforeEach에서 결제 대기 주문(18000 + 배달비 3000)을 저장함

        // when
        PaymentResponse paymentResponse = paymentService.pay(userId, orderId, "pay-key-1");

        // then
        // 승인 체크
        assertThat(paymentResponse.status()).isEqualTo(PaymentStatus.APPROVED);
        // 금액 체크
        assertThat(paymentResponse.amount()).isEqualTo(21000);
        // 주문 완료 체크
        Order order = orderRepository.findById(orderId).orElseThrow();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.ORDERED);
    }

    @Test
    @DisplayName("같은 멱등성 키로 두번 결제하면 결제는 한번만 된다.")
    void sameIdempotencyKey() {
        // given
        // @BeforeEach에서 결제 대기 주문(18000 + 배달비 3000)을 저장함

        // when
        PaymentResponse paymentResponse1 = paymentService.pay(userId, orderId, "pay-key-1");
        PaymentResponse paymentResponse2 = paymentService.pay(userId, orderId, "pay-key-1");

        // then
        // 결제1과 결제2의 paymentId가 같으면 true
        assertThat(paymentResponse1.paymentId()).isEqualTo(paymentResponse2.paymentId());

        // paymentRepository.count()가 1이면 true
        assertThat(paymentRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("이미 결제된 주문에 다른 키로 → ORDER_NOT_PAYABLE 예외")
    void duplicatePayment() {
        // given
        // 1. 먼저 결제
        paymentService.pay(userId, orderId, "pay-key-1");

        // when & then
        // 2. 이미 결제된 주문 정보를 다른 idempotencyKey로 결제 시도
        // 3. 중복결제에 대한 ORDER_NOT_PAYABLE 예외 처리
        assertThatThrownBy(() -> paymentService.pay(userId, orderId, "pay-key-2"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_NOT_PAYABLE);
    }

    @Test
    @DisplayName("남의 주문 결제 → ORDER_NOT_FOUND 예외")
    void unknownOrder() {
        // given
        // @BeforeEach에서 결제 대기 주문(18000 + 배달비 3000)을 저장함

        // when & then
        // 다른 userId로 남의 주문 결제 시도 시 ORDER_NOT_FOUND 예외 처리
        assertThatThrownBy(() -> paymentService.pay(userId + 1L, orderId, "pay-key-1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_NOT_FOUND);
    }

    @Test
    @DisplayName("이미 사용한 멱등성 키로 다른 주문을 결제하면 IDEMPOTENCY_KEY_MISMATCH 예외가 난다")
    void idempotencyKeyMismatch() {
        // given: 주문 A를 pay-key-1로 결제 + 같은 손님의 주문 B를 하나 더 저장
        paymentService.pay(userId, orderId, "pay-key-1");

        Order order2 = new Order(idGenerator.nextId(), userId, 1L, 18000, 3000, "서울시 강남구", "1168010100");
        orderRepository.save(order2);
        Long orderId2 = order2.getId();

        // when & then: 주문 B를 같은 키(pay-key-1)로 결제하면 IDEMPOTENCY_KEY_MISMATCH
        assertThatThrownBy(() -> paymentService.pay(userId, orderId2, "pay-key-1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_MISMATCH);
    }

    @Test
    @DisplayName("같은 키로 동시에 2번 결제하면 결제는 1건이고 두 응답이 같다")
    void idempotencyKeySameOrder() throws InterruptedException {
        // given
        // 스레드 2개, 결과를 담을 리스트(동시에 넣으니 Collections.synchronizedList)
        // 예외 개수는 AtomicInteger
        int threads = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);
        List<PaymentResponse> responses = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger fail = new AtomicInteger();

        // when
        // ExecutorService로 2번 pay(userId, orderId, "pay-key-1")
        // CountDownLatch로 둘 다 끝날 때까지 기다림
        // catch에서 예외 개수 +1
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    responses.add(paymentService.pay(userId, orderId, "pay-key-1"));
                } catch (Exception e) {
                    fail.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();
        executor.shutdown();

        // then
        // 예외 0개, 결제 1건, 두 응답의 결제 id가 같음
        assertThat(fail.get()).isZero();
        assertThat(paymentRepository.count()).isEqualTo(1);
        assertThat(responses.get(0).paymentId()).isEqualTo(responses.get(1).paymentId());
    }

    @Test
    @DisplayName("결제에 성공하면 outbox에 ORDER_PAID 이벤트가 PENDING으로 저장된다")
    void paidSuccessOutbox() {
        // given
        // when
        paymentService.pay(userId, orderId, "pay-key-1");

        // then
        List<OutboxEvent> events = outboxEventRepository.findByAggregateId(orderId);

        assertThat(events).hasSize(1);

        OutboxEvent event = events.get(0);
        assertThat(event.getEventType()).isEqualTo(OutboxEventType.ORDER_PAID);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);

        assertThat(outboxEventRepository.count()).isEqualTo(1);
    }

}