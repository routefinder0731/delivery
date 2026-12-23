package org.sy.delivery.outbox.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {
    List<OutboxEvent> findByAggregateId(Long aggregateId);

    List<OutboxEvent> findTop100ByStatusOrderByIdAsc(OutboxStatus status);
}
