package org.sy.delivery.notification.consumer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.sy.delivery.common.id.SnowflakeIdGenerator;
import org.sy.delivery.notification.domain.Notification;
import org.sy.delivery.notification.domain.NotificationRepository;
import org.sy.delivery.outbox.domain.OutboxEventType;

@Component
@Slf4j
@RequiredArgsConstructor
public class NotificationConsumer {

    private final NotificationRepository notificationRepository;
    private final SnowflakeIdGenerator idGenerator;

    @KafkaListener(topics = "order-events", groupId = "notification")
    @Transactional
    public void consume(ConsumerRecord<String, String> record) {
        log.info("notification received: {}", record);

        // 1. 헤더에서 eventId, eventType 꺼내기
        Long eventId = Long.valueOf(new String(record.headers().lastHeader("eventId").value()));
        OutboxEventType eventType = OutboxEventType.valueOf(new String(record.headers().lastHeader("eventType").value()));

        // 2. 이미 처리한 이벤트면 건너뜀 (at-least-once라 같은 메시지가 또 올 수 있음)
        if (notificationRepository.existsByEventId(eventId)) {
            log.info("이미 처리한 이벤트: eventId={}", eventId);
            return;
        }

        // 3. 알림 저장
        notificationRepository.save(Notification.of(idGenerator.nextId(), eventId, eventType, record.value()));
    }
}
