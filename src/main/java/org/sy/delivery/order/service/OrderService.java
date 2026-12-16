package org.sy.delivery.order.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.sy.delivery.cart.dto.CartItemInfo;
import org.sy.delivery.cart.service.CartService;
import org.sy.delivery.common.BusinessException;
import org.sy.delivery.common.ErrorCode;
import org.sy.delivery.common.id.SnowflakeIdGenerator;
import org.sy.delivery.menu.dto.MenuInfo;
import org.sy.delivery.menu.service.MenuService;
import org.sy.delivery.order.domain.Order;
import org.sy.delivery.order.domain.OrderItem;
import org.sy.delivery.order.domain.OrderItemRepository;
import org.sy.delivery.order.domain.OrderRepository;
import org.sy.delivery.order.domain.OrderStatus;
import org.sy.delivery.order.dto.OrderCreateRequest;
import org.sy.delivery.order.dto.OrderResponse;
import org.sy.delivery.store.domain.Store;
import org.sy.delivery.store.domain.StoreRepository;
import org.sy.delivery.store.dto.StoreInfo;
import org.sy.delivery.store.service.StoreService;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderService {
    private final OrderRepository orderRepository;
    private final StoreRepository storeRepository;
    private final OrderItemRepository orderItemRepository;
    private final CartService cartService;
    private final StoreService storeService;
    private final MenuService menuService;
    private final SnowflakeIdGenerator idGenerator;

    @Transactional
    public OrderResponse create(Long userId, OrderCreateRequest request) {
        List<CartItemInfo> cartItems = cartService.getCartItems(userId);

        // 장바구니에 담은 물건 있는지 체크
        if (cartItems.isEmpty()) {
            throw new BusinessException(ErrorCode.CART_EMPTY);
        }

        // 가게 영업 여부 체크
        StoreInfo storeInfo = storeService.getStoreInfo(cartItems.get(0).storeId());
        if (!storeInfo.isOpen()) {
            throw new BusinessException(ErrorCode.STORE_CLOSED);
        }

        // 배달요청한 지역 확인(동코드 기준)
        if (!storeInfo.deliversTo(request.dongCode())) {
            throw new BusinessException(ErrorCode.DELIVERY_AREA_NOT_SUPPORTED);
        }

        // 장바구니의 메뉴 id들
        List<Long> menuIds = cartItems.stream()
                .map(CartItemInfo::menuId)
                .toList();

        // 메뉴 id들로 메뉴정보들 조회
        Map<Long, MenuInfo> menus = menuService.getMenuInfos(menuIds).stream()
                .collect(Collectors.toMap(MenuInfo::id, Function.identity()));

        Long orderId = idGenerator.nextId();
        int totalAmount = 0;
        List<OrderItem> orderItems = new ArrayList<>();

        for (CartItemInfo cartItem : cartItems) {
            MenuInfo menu = menus.get(cartItem.menuId());
            if (menu == null) {
                throw new BusinessException(ErrorCode.MENU_NOT_FOUND);
            }
            if (menu.isSoldOut()) {
                throw new BusinessException(ErrorCode.MENU_SOLD_OUT);
            }
            totalAmount += menu.price() * cartItem.quantity();

            orderItems.add(new OrderItem(idGenerator.nextId(),
                    orderId,
                    menu.id(),
                    menu.name(),
                    menu.price(),
                    cartItem.quantity()
            ));
        }

        // 최소 주문 금액 확인
        if (totalAmount < storeInfo.minOrderAmount()) {
            throw new BusinessException(ErrorCode.BELOW_MIN_ORDER_AMOUNT);
        }

        // 주문 시 메뉴 재고 차감
        //for (CartItemInfo cartItem : cartItems) {
        for (CartItemInfo cartItem : cartItems.stream().sorted(Comparator.comparing(CartItemInfo::menuId)).toList()) {
            menuService.decreaseStock(cartItem.menuId(), cartItem.quantity());
        }

        // 주문 저장
        Order order = new Order(orderId, userId, storeInfo.id(), totalAmount,
                storeInfo.deliveryFee(), request.address(), request.dongCode());
        orderRepository.save(order);
        orderItemRepository.saveAll(orderItems);

        // 장바구니 비우기
        cartService.clear(userId);

        return OrderResponse.of(order, orderItems);
    }

    // 내 주문을 조회한다 (남의 주문이면 404)
    public OrderResponse getOrder(Long userId, Long orderId) {
        Order order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));
        List<OrderItem> orderItems = orderItemRepository.findAllByOrderId(orderId);
        return OrderResponse.of(order, orderItems);
    }

    // 내 주문을 취소한다 (남의 주문이면 404)
    @Transactional
    public OrderResponse cancel(Long userId, Long orderId) {
        Order order = orderRepository.findByIdAndUserIdForUpdate(orderId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));
        order.cancel();

        List<OrderItem> orderItems = orderItemRepository.findAllByOrderId(orderId);
        for (OrderItem item : orderItems.stream()
                .sorted(Comparator.comparing(OrderItem::getMenuId))
                .toList()) {
            menuService.increaseStock(item.getMenuId(), item.getQuantity());
        }

        return OrderResponse.of(order, orderItems);
    }

    // 사장님이 자기 가게 주문의 상태를 바꾼다
    @Transactional
    public OrderResponse changeStatus(Long ownerId, Long orderId, OrderStatus next) {
        // 1. 주문 조회 (없으면 ORDER_NOT_FOUND)
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));

        // 2. 주문의 가게 조회 (없으면 STORE_NOT_FOUND)
        //    order.getStoreId()로 storeRepository에서 찾기
        Store store = storeRepository.findById(order.getStoreId())
                .orElseThrow(() -> new BusinessException(ErrorCode.STORE_NOT_FOUND));

        // 3. 내 가게가 아니면 FORBIDDEN
        if (!store.isOwnedBy(ownerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }

        // 4. 상태 변경 (규칙 검사는 Order와 OrderStatus가 함)
        order.changeStatus(next);

        // 5. 주문 항목과 함께 응답
        return OrderResponse.of(order, orderItemRepository.findAllByOrderId(orderId));
    }
}
