package org.sy.delivery.outbox.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.sy.delivery.common.id.SnowflakeIdGenerator;
import org.sy.delivery.outbox.domain.OutboxEvent;
import org.sy.delivery.outbox.domain.OutboxEventRepository;
import org.sy.delivery.outbox.domain.OutboxEventType;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final SnowflakeIdGenerator idGenerator;
    private final JsonMapper jsonMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public void append(Long aggregateId, OutboxEventType type, Object event) {

        String payload =  jsonMapper.writeValueAsString(event);

        OutboxEvent outboxEvent = OutboxEvent.pending(idGenerator.nextId(), aggregateId, type, payload);
        outboxEventRepository.save(outboxEvent);
    }
}
