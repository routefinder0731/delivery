# delivery - 배달 주문 서비스

배달 주문 서비스를 백엔드 API로 구현하는 포트폴리오 프로젝트입니다.
고객·사장님의 주문 흐름(가게·메뉴 → 장바구니 → 주문 → 결제 → 주문 상태 변경)을 처음부터 끝까지 구현하고,
재고 동시성 제어, 결제 멱등성, 트랜잭션, Kafka 기반 이벤트 처리, Redis 캐시를 다루고,
AWS EC2에 GitHub Actions로 자동 배포합니다.

**바로 써 보기:** [Swagger UI](http://32.236.56.233:8080/swagger-ui/index.html) (회원가입 → 로그인 → 오른쪽 위 Authorize에 Access Token 입력)

## 기술 스택

- Java 21, Spring Boot 4.1.2, Gradle
- MySQL 8.4, Spring Data JPA, Flyway
- Redis (Refresh Token, 장바구니, 가게 목록 캐시), Kafka (Transactional Outbox)
- JUnit 5, Testcontainers (MySQL·Redis·Kafka)
- Swagger (springdoc-openapi)
- AWS EC2, Docker Compose, GitHub Actions (CI/CD), AWS Systems Manager
- 예정: k6 부하 테스트

## 진행 상황

- [x] 기반: Docker Compose(MySQL, Redis, Kafka), Flyway, Testcontainers, Snowflake ID, 공통 예외 처리
- [x] 회원가입·로그인(JWT), Refresh Token 재발급·로그아웃
- [x] 가게 등록·수정·영업 상태, 배달 지역, 우리 동네 가게 목록
- [x] 메뉴 등록·수정·판매 상태
- [x] 장바구니
- [x] 주문 생성·조회·취소(재고 복구)
- [x] 재고 차감 동시성: 100건 동시 차감 시 락 없이 89~95개 남음 → 비관적 락 0개. 낙관적 락·조건부 UPDATE와 비교해 비관적 락 채택(ADR-0007)
- [x] 결제: Mock PG, Idempotency-Key로 중복 결제 방지(같은 키 동시 요청 포함), 실패 기록을 남기고 다른 키로 재시도 허용
- [x] 주문 상태 변경: 사장님이 조리 → 배달 → 완료 순서로만 변경
- [x] Kafka 이벤트: 결제 성공을 같은 트랜잭션에서 Outbox에 저장 → Relay가 Kafka로 발행 → 알림 컨슈머가 eventId로 중복 소비 방지
- [x] Swagger API 문서(JWT 인증 포함), GitHub Actions로 PR·main push마다 전체 테스트 자동 실행
- [x] AWS 배포: EC2 한 대에 Docker Compose로 MySQL·Redis·Kafka·앱 실행
- [x] 자동 배포(CD): main에 머지되면 테스트 통과 후 SSM으로 EC2에 배포하고 헬스 체크까지 확인 (SSH 포트를 열지 않음)
- [x] Redis 캐시: 우리 동네 가게 목록에 Cache-Aside, 가게 변경 시 커밋 후 캐시 삭제, TTL 10분. 재고가 주문마다 바뀌는 메뉴 목록은 제외
- [ ] k6 부하 테스트로 캐시 전후 비교

**이후 계획**
- [ ] 주문 상태 변경 이벤트 발행
- [ ] readOnly 트랜잭션의 replica 라우팅 (Docker Compose에 MySQL replica 구성만 되어 있음)
- [ ] 배포 실패 시 자동 롤백, 모니터링
- [ ] 배차, 정산 배치

통합 테스트 153개 (실제 MySQL·Redis·Kafka를 Testcontainers로 띄워 검증)

## 구현된 API

모든 경로는 `/api/v1` 아래에 있습니다.
배포된 서버의 [Swagger UI](http://32.236.56.233:8080/swagger-ui/index.html)에서 직접 호출해 볼 수 있습니다.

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
| 사장님 | PATCH | /owner/orders/{orderId}/status | 주문 상태 변경 (조리·배달·완료) |
| 고객 | GET | /stores?dongCode=&category= | 우리 동네 영업 중 가게 |
| 고객 | GET | /stores/{storeId}/menus | 가게 메뉴 |
| 고객 | GET · DELETE | /cart | 장바구니 조회·비우기 (204) |
| 고객 | POST | /cart/items | 메뉴 담기 |
| 고객 | PATCH · DELETE | /cart/items/{menuId} | 수량 변경·빼기 (204) |
| 고객 | POST | /orders | 장바구니로 주문 생성 (201) |
| 고객 | GET | /orders/{orderId} | 내 주문 상세 |
| 고객 | POST | /orders/{orderId}/cancel | 결제 전 주문 취소, 재고 복구 |
| 고객 | POST | /orders/{orderId}/payments | 결제 (Idempotency-Key 헤더 필수) |

## 배포 구조

```
개발자 ──PR──▶ GitHub ──▶ GitHub Actions
                           ├─ test   : PR·main push마다 ./gradlew test (Testcontainers)
                           └─ deploy : main push + test 통과 시
                                       └─ AWS SSM Run Command ──▶ EC2 (Ubuntu, ap-southeast-2)
                                                                   └─ Docker Compose
                                                                      ├─ app (Spring Boot, :8080)
                                                                      ├─ MySQL 8.4
                                                                      ├─ Redis 7.4
                                                                      └─ Kafka
```

- **테스트한 커밋만 배포:** `git pull` 대신 테스트를 통과한 커밋(SHA)을 지정해 fast-forward 합니다.
- **SSH 대신 SSM:** 22번 포트를 GitHub에 열지 않고 AWS API로 명령을 보냅니다. 배포용 IAM 사용자는 이 서버에 명령을 보내고 결과를 보는 권한만 가집니다.
- **헬스 체크:** 배포 후 `/v3/api-docs`가 200을 줄 때까지 최대 3분 기다리고, 실패하면 워크플로가 실패로 표시됩니다.

## Redis 캐시

| 대상 | 적용 | 이유 |
|---|---|---|
| 우리 동네 가게 목록 | ✅ | 조회가 가장 많고, 사장님이 가게 정보를 바꿀 때만 변경됨 |
| 가게 메뉴 목록 | ❌ | 응답의 재고가 주문마다 바뀌어 적중률이 낮고, 오래된 재고를 보여 줄 위험 |

- **Cache-Aside:** 캐시에 없으면 DB에서 읽어 저장 (`@Cacheable`, 키 `storesInDong::{동네코드}:{카테고리}`)
- **쓰기 시 삭제:** 가게 정보·영업 상태·배달 지역 변경 시 `@CacheEvict(allEntries = true)`. 가게 하나가 여러 동네 목록에 들어 있어 키를 계산하는 대신 드문 쓰기에서 통째로 지웁니다.
- **커밋 후 삭제:** `transactionAware()`로 트랜잭션 커밋 뒤에 지워, 커밋 전 옛 값이 다시 캐시되는 것을 막습니다.
- **TTL 10분:** 삭제 누락에 대비한 안전망

설계 내용: [docs/design.md](docs/design.md)  
설계 결정 이유: [docs/adr/](docs/adr/README.md)
