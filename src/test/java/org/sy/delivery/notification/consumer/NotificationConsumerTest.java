package org.sy.delivery.notification.consumer;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.sy.delivery.notification.domain.NotificationRepository;
import org.sy.delivery.support.IntegrationTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class NotificationConsumerTest extends IntegrationTestSupport {

    @Autowired
    NotificationConsumer notificationConsumer;

    @Autowired
    NotificationRepository notificationRepository;

    @AfterEach
    void cleanUp() {
        notificationRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("같은 이벤트를 두 번 받아도 알림은 1건만 저장된다")
    void duplicateEvent() {
        // given: Relay가 보내는 것과 같은 모양의 메시지
        ConsumerRecord<String, String> record =
                new ConsumerRecord<>("order-events", 0, 0L, "9001", "{\"orderId\": 9001}");
        record.headers().add("eventId", "501".getBytes());
        record.headers().add("eventType", "ORDER_PAID".getBytes());

        // when: 같은 메시지를 두 번 처리
        notificationConsumer.consume(record);
        notificationConsumer.consume(record);

        // then: eventId 501 알림은 1건
        assertThat(notificationRepository.findAll())
                .filteredOn(n -> n.getEventId().equals(501L))
                .hasSize(1);
    }
}