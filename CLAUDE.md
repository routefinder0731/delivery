# CLAUDE.md

## 프로젝트
배달 주문 서비스 포트폴리오. Spring Boot 4, Java 21, MySQL 8.4, Redis, Kafka.
구조와 흐름은 docs/design.md, 설계 결정은 docs/adr/, 기능 명세는 docs/specs/.

## 작업 방식
- 코드는 내가 직접 작성한다. Claude는 설계·설명·리뷰·디버깅만 한다.
- 답변은 한국어로 한다.
- 새 기능은 docs/specs/에 명세를 먼저 쓰고 시작한다.
- 중요한 설계 결정은 docs/adr/에 ADR로 남긴다.

## 코드 규칙
- 패키지: org.sy.delivery.{도메인}.{controller|service|domain|dto}
- 쓰기 메서드는 @Transactional (클래스는 readOnly = true)
- 예외는 BusinessException + ErrorCode
- 스키마 변경은 Flyway 새 버전 파일로만 (기존 파일 수정 금지)

## 테스트
- 통합 테스트는 IntegrationTestSupport 상속 (Testcontainers)
- 예외 검증은 assertThatThrownBy + extracting("errorCode")
- when 뒤에는 DB에서 다시 읽어서 확인