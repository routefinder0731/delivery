# Kafka + Outbox 명세

## 목적
결제·주문 상태 변경은 DB에 즉시 반영하고, 알림처럼 늦어도 되는 일은 Kafka로 비동기 처리한다.
알림이 실패해도 결제는 취소되지 않아야 한다.

## 즉시 DB / 비동기 구분
- 즉시 DB: 주문 생성+재고 차감, 결제 승인, 주문 취소+재고 복구, 상태 변경
- Kafka 비동기: 결제 완료 → 사장님 새 주문 알림, 상태 변경 → 손님 알림
- 기준: 사용자가 응답을 받을 때 이미 끝나 있어야 하는가

## 왜 Outbox인가 (이중 쓰기 문제)
DB 커밋과 Kafka 발행은 하나의 트랜잭션으로 묶을 수 없다.
- 트랜잭션 안에서 발행 → 발행 후 롤백되면 없는 결제의 알림이 나간다
- 커밋 후 발행 → 그 사이 서버가 죽으면 이벤트가 사라진다
  그래서 이벤트를 같은 트랜잭션에서 outbox 테이블에 저장하고, 별도 스케줄러가 Kafka로 보낸다.

## 이벤트
- 토픽: order-events, 키: orderId (같은 주문 이벤트는 순서 보장)
- ORDER_PAID: orderId, storeId, userId, amount
- ORDER_STATUS_CHANGED: orderId, userId, status

## Outbox 테이블 (V10)
outbox_events: id, aggregate_id(orderId), event_type, payload(JSON), status(PENDING/SENT), created_at, sent_at
인덱스: (status, id)

## 발행 흐름
1. PaymentService.pay 성공 / OrderService.changeStatus에서 같은 트랜잭션으로 outbox 저장
2. OutboxRelay가 1초마다 PENDING 100건을 id 순으로 조회
3. Kafka로 보내고 응답을 받으면 SENT로 변경
4. 실패하면 PENDING으로 남겨 다음 주기에 다시 보낸다 (최소 1번 전달 → 중복 가능)

## 컨슈머 (중복 처리)
- NotificationConsumer가 order-events를 받아 notifications 테이블(V11)에 저장
- notifications.event_id UNIQUE → 같은 이벤트가 두 번 와도 알림은 1건

## 테스트
1. 결제 성공 → outbox에 ORDER_PAID PENDING 1건
2. 결제 실패 → outbox 0건
3. Relay 실행 → SENT로 바뀌고 Kafka에 메시지 도착 (Testcontainers Kafka)
4. 같은 이벤트 2번 소비 → 알림 1건

## 이번 범위 밖
- 서버 여러 대일 때 Relay 중복 실행 (SELECT ... FOR UPDATE SKIP LOCKED) → ADR에 언급만
- 오래된 SENT 행 삭제