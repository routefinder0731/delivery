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
import org.sy.delivery.order.domain.Order;
import org.sy.delivery.order.domain.OrderRepository;
import org.sy.delivery.order.domain.OrderStatus;
import org.sy.delivery.outbox.domain.OutboxEventRepository;
import org.sy.delivery.payment.domain.PaymentRepository;
import org.sy.delivery.payment.service.PaymentService;
import org.sy.delivery.store.domain.Store;
import org.sy.delivery.store.domain.StoreCategory;
import org.sy.delivery.store.domain.StoreRepository;
import org.sy.delivery.support.IntegrationTestSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


@SpringBootTest
class OrderStatusChangeTest extends IntegrationTestSupport {

    private static final Long OWNER_ID = 100L;   // 사장님 (손님 1L과 다른 번호)

    @Autowired
    OrderRepository orderRepository;

    @Autowired
    StoreRepository storeRepository;

    @Autowired
    PaymentService paymentService;

    @Autowired
    SnowflakeIdGenerator idGenerator;

    @Autowired
    OrderService orderService;

    @Autowired
    PaymentRepository paymentRepository;

    @Autowired
    OutboxEventRepository outboxEventRepository;

    Long orderId;

    @AfterEach
    void cleanUp() {
        paymentRepository.deleteAllInBatch();
        orderRepository.deleteAllInBatch();
        storeRepository.deleteAll();
        outboxEventRepository.deleteAllInBatch();
    }

    @BeforeEach
    void setUp() {
        // 사장님의 가게
        Store store = new Store(idGenerator.nextId(), OWNER_ID, "치킨집", StoreCategory.CHICKEN, 15000, 3000);
        storeRepository.save(store);

        // 그 가게에 들어온 주문 (손님 1L)
        Order order = new Order(idGenerator.nextId(), 1L, store.getId(), 18000, 3000, "서울시 강남구", "1168010100");
        orderRepository.save(order);
        orderId = order.getId();

        // 결제해서 ORDERED로 만들어 둔다
        paymentService.pay(order.getUserId(), orderId, "pay-key-1");
    }

    @Test
    @DisplayName("사장님이 상태를 바꾸면 성공")
    void changeStatus() {
        // given
        // when
        orderService.changeStatus(OWNER_ID, orderId, OrderStatus.COOKING);

        // then
        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.COOKING);
    }

    @Test
    @DisplayName("단계를 건너뛰면 실패")
    void skipStep() {
        // given
        // when
        // then
        assertThatThrownBy(() -> orderService.changeStatus(OWNER_ID, orderId, OrderStatus.DELIVERED))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_STATUS_NOT_CHANGEABLE);
        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.ORDERED);
    }

    @Test
    @DisplayName("남의 가게 주문이면 FORBIDDEN (OWNER_ID 대신 다른 번호로 호출)")
    void getOthersOrder() {
        // given
        // when
        // then
        assertThatThrownBy(() -> orderService.changeStatus(OWNER_ID + 1L, orderId, OrderStatus.COOKING))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);
    }
}