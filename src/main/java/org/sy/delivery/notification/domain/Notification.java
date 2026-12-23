package org.sy.delivery.notification.domain;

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
import org.sy.delivery.outbox.domain.OutboxEventType;

@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification extends BaseEntity {

    private Long eventId;

    @Enumerated(EnumType.STRING)
    private OutboxEventType eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    private String payload;

    public static Notification of(Long id, Long eventId, OutboxEventType eventType, String payload) {
        return new Notification(id, eventId, eventType, payload);
    }

    private Notification(Long id, Long eventId, OutboxEventType eventType, String payload) {
        super(id);
        this.eventId = eventId;
        this.eventType = eventType;
        this.payload = payload;
    }
}
