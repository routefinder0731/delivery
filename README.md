# delivery - 배달 주문 서비스

배달의민족과 같은 배달 주문 서비스를 백엔드 API로 구현하는 포트폴리오 프로젝트입니다.
고객·사장님·라이더 3가지 역할의 주문 흐름을 처음부터 끝까지 구현하고,
동시성 제어, 트랜잭션, 이벤트 기반 처리, 캐싱, DB 이중화를 다룹니다.

## 기술 스택

- Java 21, Spring Boot 4.1.2, Gradle
- MySQL 8 (master 1 + replica 1), Spring Data JPA
- Redis, Kafka, WebSocket(STOMP)
- JUnit 5, Testcontainers, k6
- AWS EC2, GitHub Actions, CloudWatch, Prometheus·Grafana (예정)

## 진행 상황

2026.12.14에 MVP를 공개했습니다(주문 생성까지 동작). 결제·주문 상태 변경은 12.16까지, 고도화는 12.21까지 진행합니다.

- [x] 기반: Docker Compose(MySQL master·replica, Redis, Kafka), Flyway, Testcontainers, Snowflake ID, 공통 예외 처리
- [x] 회원가입·로그인(JWT), Refresh Token 재발급·로그아웃
- [x] 가게 등록·수정·영업 상태, 배달 지역, 우리 동네 가게 목록
- [x] 메뉴 등록·수정·판매 상태
- [x] 장바구니
- [x] 주문 생성·조회
- [x] 재고 차감 동시성: 100건 동시 차감 시 락 없이 89~95개 남음 → 비관적 락 0개. 낙관적 락·조건부 UPDATE와 비교해 비관적 락 채택(ADR-0007)
- [ ] 결제 (Mock PG, 멱등성) (진행 중)
- [ ] 주문 상태 변경 (수락·조리·배달·취소) (진행 중)
- [ ] Kafka 이벤트(Transactional Outbox)·실시간 알림
- [ ] Redis 캐싱, readOnly 트랜잭션의 replica 라우팅
- [ ] AWS 배포(EC2 + Docker Compose, GitHub Actions)
- [ ] 모니터링(Actuator·Prometheus·Grafana)
- [ ] 부하 테스트(k6)

**이후 계획**
- [ ] 배차 (라이더 콜 수락 동시성, 조건부 UPDATE)
- [ ] 정산 배치

통합 테스트 129개 (실제 MySQL·Redis를 Testcontainers로 띄워 검증)

## 구현된 API

모든 경로는 `/api/v1` 아래에 있습니다.

| 역할 | Method | Path | 설명 |
|---|---|---|---|
| 공통 | POST | /auth/signup | 회원가입 (201) |
| 공통 | POST | /auth/login | 로그인, Access·Refresh Token 발급 |
| 공통 | POST | /auth/reissue | 토큰 재발급 (Refresh Token 1회용) |
| 공통 | POST | /auth/logout | 로그아웃 (204) |
| 공통 | GET | /users/me | 내 정보 |
| 사장님 | POST · GET | /owner/stores | 가게 등록 (201), 내 가게 목록 |
| 사장님 | PATCH | /owner/stores/{storeId} | 가게 정보 수정 |
| 사장님 | PATCH | /owner/stores/{storeId}/status | 영업 시작·종료 |
| 사장님 | PUT | /owner/stores/{storeId}/delivery-areas | 배달 지역 전체 교체 |
| 사장님 | POST | /owner/stores/{storeId}/menus | 메뉴 등록 (201) |
| 사장님 | PATCH | /owner/stores/{storeId}/menus/{menuId} | 메뉴 수정 |
| 사장님 | PATCH | /owner/stores/{storeId}/menus/{menuId}/status | 판매 중·품절 |
| 고객 | GET | /stores?dongCode=&category= | 우리 동네 영업 중 가게 |
| 고객 | GET | /stores/{storeId}/menus | 가게 메뉴 |
| 고객 | GET · DELETE | /cart | 장바구니 조회·비우기 (204) |
| 고객 | POST | /cart/items | 메뉴 담기 |
| 고객 | PATCH · DELETE | /cart/items/{menuId} | 수량 변경·빼기 (204) |
| 고객 | POST | /orders | 장바구니로 주문 생성 (201) |
| 고객 | GET | /orders/{orderId} | 내 주문 상세 |

설계 내용은 [docs/design.md](docs/design.md)에, 설계 결정의 이유는 [docs/adr/](docs/adr/README.md)에 정리되어 있습니다.
