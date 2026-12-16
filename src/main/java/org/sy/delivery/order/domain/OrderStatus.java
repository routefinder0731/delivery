package org.sy.delivery.order.domain;

public enum OrderStatus {
    PENDING_PAYMENT,    // 결제 대기
    ORDERED,            // 결제 완료, 사장님 수락 대기
    COOKING,            // 조리 중
    RIDER_ASSIGNED,     // 배차 완료
    DELIVERING,         // 배달 중
    DELIVERED,          // 배달 완료
    CANCELED;            // 취소

    // 이 상태에서 next 상태로 바꿀 수 있는가
    public boolean canChangeTo(OrderStatus next) {
        return switch (this) {
            case ORDERED -> next == COOKING;
            case COOKING -> next == DELIVERING;
            case DELIVERING -> next == DELIVERED;
            default -> false;   // 나머지는 사장님이 바꿀 수 없음
        };
    }
}

