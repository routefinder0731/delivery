package org.sy.delivery.payment.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.sy.delivery.common.id.SnowflakeIdGenerator;
import org.sy.delivery.order.domain.Order;
import org.sy.delivery.order.domain.OrderRepository;
import org.sy.delivery.order.domain.OrderStatus;
import org.sy.delivery.payment.domain.PaymentRepository;
import org.sy.delivery.payment.domain.PaymentStatus;
import org.sy.delivery.payment.dto.PaymentResponse;
import org.sy.delivery.support.IntegrationTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class PaymentServiceTest extends IntegrationTestSupport {

    @Autowired
    PaymentRepository paymentRepository;

    @Autowired
    OrderRepository orderRepository;

    @Autowired
    SnowflakeIdGenerator idGenerator;

    @Autowired
    private PaymentService paymentService;

    Long orderId;
    Long userId;

    @AfterEach
    void cleanUp() {
        paymentRepository.deleteAllInBatch();
        orderRepository.deleteAllInBatch();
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

    // 같은 키로 두 번 → 두 응답의 paymentId가 같고, paymentRepository.count()가 1 (오늘의 핵심)
    // 이미 결제된 주문에 다른 키로 → ORDER_NOT_PAYABLE 예외
    // 남의 주문 결제 → ORDER_NOT_FOUND 예외





}