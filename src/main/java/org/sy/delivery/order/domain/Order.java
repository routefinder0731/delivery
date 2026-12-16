package org.sy.delivery.order.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.sy.delivery.common.BusinessException;
import org.sy.delivery.common.ErrorCode;
import org.sy.delivery.common.entity.BaseEntity;

import java.time.Instant;

@Entity
@Table(name = "orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order extends BaseEntity {

    private Long userId;
    private Long storeId;

    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    private int totalAmount;
    private int deliveryFee;
    private String address;
    private String dongCode;
    private Instant orderedAt;

    // 새 주문은 결제 대기 상태로 시작한다.
    public Order(Long id, Long userId, Long storeId, int totalAmount, int deliveryFee,
                 String address, String dongCode) {
        super(id);
        this.userId = userId;
        this.storeId = storeId;
        this.status = OrderStatus.PENDING_PAYMENT;
        this.totalAmount = totalAmount;
        this.deliveryFee = deliveryFee;
        this.address = address;
        this.dongCode = dongCode;
        this.orderedAt = Instant.now();
    }

    // 결제할 금액 (메뉴 합계 + 배달비)
    public int getPaymentAmount() {
        return totalAmount + deliveryFee;
    }

    // 결제 가능한 상태인지 확인 (결제 대기가 아니면 예외)
    public void checkPayable() {
        if (status != OrderStatus.PENDING_PAYMENT) {
            throw new BusinessException(ErrorCode.ORDER_NOT_PAYABLE);
        }
    }

    // 결제 후 주문 완료로 변경 ( 결제 대기 상태에서만 가능)
    public void markPaid() {
        checkPayable();
        status = OrderStatus.ORDERED;
    }

    // 결제 대기가 아니면 예외 / 맞으면 CANCELED
    public void cancel() {
        if (status != OrderStatus.PENDING_PAYMENT) {
            throw new BusinessException(ErrorCode.ORDER_NOT_CANCELABLE);
        }
        status = OrderStatus.CANCELED;
    }

    public void changeStatus(OrderStatus next){
        if (!status.canChangeTo(next)) {
            throw new BusinessException(ErrorCode.ORDER_STATUS_NOT_CHANGEABLE);
        }
        this.status = next;
    }

}
