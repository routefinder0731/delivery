package org.sy.delivery.payment.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.sy.delivery.common.id.SnowflakeIdGenerator;
import org.sy.delivery.order.domain.Order;
import org.sy.delivery.order.domain.OrderRepository;
import org.sy.delivery.order.domain.OrderStatus;
import org.sy.delivery.outbox.domain.OutboxEvent;
import org.sy.delivery.outbox.domain.OutboxEventRepository;
import org.sy.delivery.outbox.domain.OutboxEventType;
import org.sy.delivery.outbox.domain.OutboxStatus;
import org.sy.delivery.payment.domain.PaymentRepository;
import org.sy.delivery.payment.domain.PaymentStatus;
import org.sy.delivery.payment.dto.PaymentResponse;
import org.sy.delivery.payment.pg.PgClient;
import org.sy.delivery.payment.pg.PgResult;
import org.sy.delivery.support.IntegrationTestSupport;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;

@SpringBootTest
class PaymentFailureTest extends IntegrationTestSupport {

    @MockitoBean
    PgClient pgClient;

    // @Autowired PaymentService, PaymentRepository, OrderRepository, SnowflakeIdGenerator
    @Autowired
    PaymentService paymentService;

    @Autowired
    PaymentRepository paymentRepository;

    @Autowired
    OrderRepository orderRepository;

    @Autowired
    OutboxEventRepository outboxEventRepository;

    @Autowired
    SnowflakeIdGenerator idGenerator;

    @AfterEach
    void cleanUp() {
        paymentRepository.deleteAllInBatch();
        orderRepository.deleteAllInBatch();
        outboxEventRepository.deleteAllInBatch();
    }

    private Long orderId;
    private Long userId;

    @BeforeEach
    void setUp() {
        Order order = new Order(idGenerator.nextId(), 1L, 1L, 18000, 3000, "서울시 강남구", "1168010100");
        orderRepository.save(order);
        orderId = order.getId();
        userId = order.getUserId();
    }

    @Test
    @DisplayName("PG가 거절하면 실패 결제가 저장되고 주문은 결제 대기로 남는다.")
    void pgRejected() {
        // given
        // PG가 거절하도록 설정
        given(pgClient.approve(any(), anyInt())).willReturn(new PgResult(false, null));

        // when
        PaymentResponse paymentResponse = paymentService.pay(userId, orderId, "pay-key-1");

        // then
        // 응답 FAILED, 결제 1건 저장, 주문은 PENDING_PAYMENT
        assertThat(paymentResponse.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(paymentRepository.count()).isEqualTo(1);
        assertThat(orderRepository.findById(orderId).orElseThrow()
                .getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
    }

    @Test
    @DisplayName("결제가 실패해도 새 키로 다시 결제하면 성공하고 주문이 ORDERED가 된다")
    void retryAfterFailure() {
        // given: 첫 번째 거절, 두 번째 승인
        given(pgClient.approve(any(), anyInt()))
                .willReturn(new PgResult(false, null), new PgResult(true, "mock_pg_1"));

        // when: pay-key-1 실패 → pay-key-2로 재시도
        PaymentResponse first = paymentService.pay(userId, orderId, "pay-key-1");
        PaymentResponse second = paymentService.pay(userId, orderId, "pay-key-2");

        // then
        // 첫벗째 응답 = FAILED, 두 번째 응답 = APPROVED
        assertThat(first.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(second.status()).isEqualTo(PaymentStatus.APPROVED);

        // 결제 2건(FAILED 1, APPROVED 1)
        assertThat(paymentRepository.count()).isEqualTo(2);
        // 주문 ORDERED
        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.ORDERED);
    }

    @Test
    @DisplayName("PG가 거절하면 outbox 이벤트는 저장되지 않는다")
    void pgRejectedOutbox() {
        // given
        // PG가 거절하도록 설정
        given(pgClient.approve(any(), anyInt())).willReturn(new PgResult(false, null));

        // when
        paymentService.pay(userId, orderId, "pay-key-1");

        // then
        assertThat(outboxEventRepository.findByAggregateId(orderId)).isEmpty();
    }
}