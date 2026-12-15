package org.sy.delivery.payment.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.sy.delivery.common.entity.BaseEntity;

@Entity
@Table(name = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment extends BaseEntity {

    private Long orderId;

    private String idempotencyKey;

    private int amount;

    @Enumerated(EnumType.STRING)
    private PaymentStatus status;

    private String pgTransactionId;

    // 승인된 결제를 만든다
    public static Payment approved(Long id, Long orderId, String idempotencyKey, int amount, String pgTransactionId) {
        return new Payment(id, orderId, idempotencyKey, amount, PaymentStatus.APPROVED, pgTransactionId);
    }

    // 실패한 결제를 만든다 (승인 번호 없음)
    public static Payment failed(Long id, Long orderId, String idempotencyKey, int amount) {
        return new Payment(id, orderId, idempotencyKey, amount, PaymentStatus.FAILED, null);
    }

    // 생성은 위의 두 메서드로만 한다
    private Payment(Long id, Long orderId, String idempotencyKey, int amount, PaymentStatus status, String pgTransactionId) {
        super(id);
        this.orderId = orderId;
        this.idempotencyKey = idempotencyKey;
        this.amount = amount;
        this.status = status;
        this.pgTransactionId = pgTransactionId;
    }
}
