package org.sy.delivery.outbox.domain;


import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.sy.delivery.common.entity.BaseEntity;

import java.time.LocalDateTime;

@Entity
@Table(name = "outbox_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxEvent extends BaseEntity {

    private Long aggregateId;

    @Enumerated(EnumType.STRING)
    private OutboxEventType eventType;

    @Enumerated(EnumType.STRING)
    private OutboxStatus status;

    private LocalDateTime sentAt;

    // JSON 컬럼과 매핑
    @JdbcTypeCode(SqlTypes.JSON)
    private String payload;

    // 1) 보낼 이벤트를 만든다 (항상 PENDING으로 시작)
    public static OutboxEvent pending(Long id, Long aggregateId, OutboxEventType eventType, String payload){
        return new OutboxEvent(id, aggregateId, eventType, payload);
    }

    // 2) Kafka로 보냈으면 SENT로 바꾸고 보낸 시각 기록
    public void markSent(){
        this.status = OutboxStatus.SENT;
        this.sentAt = LocalDateTime.now();
    }

    // 생성자
    private OutboxEvent(Long id, Long aggregateId, OutboxEventType eventType, String payload) {
        super(id);
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.payload = payload;
        this.status = OutboxStatus.PENDING;
    }
}
