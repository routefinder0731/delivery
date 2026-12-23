package org.sy.delivery.outbox.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Headers;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.sy.delivery.outbox.domain.OutboxEvent;
import org.sy.delivery.outbox.domain.OutboxEventRepository;
import org.sy.delivery.outbox.domain.OutboxStatus;

import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class OutboxRelay {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void relay() {
        // 1. PENDING 100건을 id 순으로
        List<OutboxEvent> outboxEvents =
                outboxEventRepository.findTop100ByStatusOrderByIdAsc(OutboxStatus.PENDING);

        // 2. 하나씩
        for (OutboxEvent event : outboxEvents) {
            ProducerRecord<String, String> record = new ProducerRecord<>(
                    "order-events",
                    String.valueOf(event.getAggregateId()), event.getPayload() );

            record.headers().add("eventId", String.valueOf(event.getId()).getBytes());
            record.headers().add("eventType", event.getEventType().name().getBytes());

            try {
                kafkaTemplate.send(record).get();
                event.markSent();
            } catch (Exception e) {
                log.warn("outbox 발행 실패, 다음 주기에 재시도: outboxId={}", event.getId(), e);
                break;
            }
        }
    }
}