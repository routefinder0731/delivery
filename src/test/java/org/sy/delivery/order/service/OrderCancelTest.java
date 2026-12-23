package org.sy.delivery.order.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.sy.delivery.common.BusinessException;
import org.sy.delivery.common.ErrorCode;
import org.sy.delivery.common.id.SnowflakeIdGenerator;
import org.sy.delivery.menu.domain.Menu;
import org.sy.delivery.menu.domain.MenuRepository;
import org.sy.delivery.order.domain.Order;
import org.sy.delivery.order.domain.OrderItem;
import org.sy.delivery.order.domain.OrderItemRepository;
import org.sy.delivery.order.domain.OrderRepository;
import org.sy.delivery.order.domain.OrderStatus;
import org.sy.delivery.outbox.domain.OutboxEventRepository;
import org.sy.delivery.payment.domain.PaymentRepository;
import org.sy.delivery.payment.service.PaymentService;
import org.sy.delivery.support.IntegrationTestSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


@SpringBootTest
class OrderCancelTest extends IntegrationTestSupport {

    @Autowired
    OrderService orderService;

    @Autowired
    OrderRepository orderRepository;

    @Autowired
    OrderItemRepository orderItemRepository;

    @Autowired
    MenuRepository menuRepository;

    @Autowired
    SnowflakeIdGenerator idGenerator;

    @Autowired
    PaymentService paymentService;

    @Autowired
    PaymentRepository paymentRepository;

    @Autowired
    OutboxEventRepository outboxEventRepository;

    Long menuId;
    Long orderId;
    Long userId;

    @AfterEach
    void cleanUp() {
        orderItemRepository.deleteAllInBatch();
        orderRepository.deleteAllInBatch();
        menuRepository.deleteAllInBatch();
        paymentRepository.deleteAllInBatch();
        outboxEventRepository.deleteAllInBatch();
    }

    @BeforeEach
    void setUp() {
        // 메뉴: 원래 재고 10개 중 2개가 주문으로 빠진 상태 → 8개
        Menu menu = new Menu(idGenerator.nextId(), 1L, "후라이드", 18000, 8);
        menuRepository.save(menu);
        menuId = menu.getId();


        // 결제 대기 주문 + 주문 항목(후라이드 2개)
        Order order = new Order(idGenerator.nextId(), 1L, 1L, 36000, 3000, "서울시 강남구", "1168010100");
        orderRepository.save(order);
        orderId = order.getId();
        userId = order.getUserId();

        orderItemRepository.save(new OrderItem(idGenerator.nextId(), orderId, menuId, "후라이드", 18000, 2));
    }


    @Test
    @DisplayName("취소하면 주문 CANCELED, 재고 8 -> 10")
    void cancel() {
        // given
        // when
        orderService.cancel(userId, orderId);

        // then
        Order order = orderRepository.findById(orderId).orElseThrow();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
        assertThat(menuRepository.findById(menuId).orElseThrow().getStock()).isEqualTo(10);
    }

    @Test
    @DisplayName("결제된 주문은 취소 불가")
    void cancelPaidOrder() {
        // given
        // 결제 호출
        paymentService.pay(userId, orderId, "pay-key-1");

        // when & then
        // 결제 된 주문 취소 시도 -> 예외
        assertThatThrownBy(() -> orderService.cancel(userId, orderId))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_NOT_CANCELABLE);

        assertThat(menuRepository.findById(menuId).orElseThrow().getStock()).isEqualTo(8);
        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.ORDERED);
    }

}