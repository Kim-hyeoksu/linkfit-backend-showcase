# Linkfit Backend Showcase

링크핏에서 **PT 신청을 승인하거나 거절하고, 재제안한 일정을 확정하는 규칙**을 코드로 살펴보는 Spring Boot 백엔드 사례입니다. 실제 커뮤니티나 운동 앱을 기동하지 않고 Java 17과 Gradle로 서비스·도메인·API 테스트를 실행할 수 있습니다. PostgreSQL 통합 테스트는 전용 임시 DB에서 실행합니다.

## 첫 사례 · PT 일정의 상태 전이와 동시 변경

신청할 때 유효했던 일정도 승인 직전에는 이미 지나갔거나 다른 일정과 겹칠 수 있습니다. 그래서 승인·수락 시 매칭 관계와 시간, 예약 충돌, 남은 횟수를 다시 검사합니다. 동시에 같은 일정에 승인과 거절이 들어오는 경우에는 JPA의 `@Version`으로 한쪽의 변경이 다른 쪽을 덮어쓰지 않게 합니다.

| 먼저 볼 코드 | 확인할 내용 |
| --- | --- |
| [상태·권한 표와 예약 정책](docs/PT_SCHEDULE_VALIDATION.md) | 신청 → 승인 또는 재제안 → 회원 수락의 흐름, 거절·만료 조건 |
| [PtScheduleService](src/main/java/com/linkfit/linkfit_web/matching/application/PtScheduleService.java) · [PtScheduleRepository](src/main/java/com/linkfit/linkfit_web/matching/domain/PtScheduleRepository.java) | 확정 직전 재검증, 제안 시간 기준 충돌 조회, 자기 일정 제외, 잔여 횟수 |
| [PtSchedule](src/main/java/com/linkfit/linkfit_web/matching/domain/PtSchedule.java) · [V22 마이그레이션](src/main/resources/db/migration/V22__add_pt_schedule_version.sql) | 같은 일정의 버전 충돌 감지와 기존 행 초기화 |
| [PtSchedulePostgresTest](src/test/java/com/linkfit/linkfit_web/matching/PtSchedulePostgresTest.java) | 독립된 두 트랜잭션으로 같은 일정을 승인·거절할 때 하나만 커밋되는지 확인 |
| [PtScheduleController](src/main/java/com/linkfit/linkfit_web/matching/presentation/PtScheduleController.java) · [컨트롤러 테스트](src/test/java/com/linkfit/linkfit_web/matching/PtScheduleControllerTest.java) | 요청 검증, 인증 사용자 전달, 낙관적 잠금 예외의 HTTP 409 매핑 |
| [만료 스케줄러](src/main/java/com/linkfit/linkfit_web/matching/application/PtScheduleExpirationScheduler.java) · [시간 설정](src/main/java/com/linkfit/linkfit_web/config/PtScheduleTimeConfig.java) | 대기 일정 만료 처리와 시간 기준 |

`@Version`은 **같은 일정 행**의 동시 변경을 보호합니다. 별개의 신규 일정이 동시에 같은 시간대를 예약하거나 잔여 횟수를 초과하는 경쟁에는 트레이너·회원 또는 매칭 단위의 추가 동시성 제어가 필요합니다.

## 직접 확인하기

JDK 17이 필요합니다. macOS/Linux에서는 Gradle Wrapper로 다음 명령을 실행합니다.

```bash
./gradlew clean build
```

이 명령으로 서비스·도메인·컨트롤러 테스트 68개를 실행합니다. 전용 DB 환경 변수가 없으면 PostgreSQL 통합 테스트 클래스는 건너뜁니다. 산출물은 코드 검토·테스트용 일반 JAR입니다.

PostgreSQL 16로 통합 테스트를 재현하려면 `initdb`, `pg_ctl`, `createdb`가 설치된 환경에서 실행합니다. `pg_config`로 위치를 찾을 수 없으면 `PG_BIN`에 설치 디렉터리의 `bin` 경로를 지정합니다.

```bash
./scripts/test-pt-postgres.sh
```

스크립트는 새 임시 디렉터리에 PostgreSQL을 초기화하고, 루프백의 기본 포트 55439에 `linkfit_pt_test`를 생성한 뒤 PT 테스트 87개를 실행합니다. 종료 시 자체 DB 인스턴스와 임시 데이터를 정리합니다. 포트가 사용 중이면 `PT_TEST_PORT=55440 ./scripts/test-pt-postgres.sh`처럼 변경합니다. 결과 HTML은 실행 후 `build/reports/tests/test/index.html`에서 엽니다.

2026-12-10 로컬 검증에서 일반 빌드의 테스트 68개가 통과했습니다. 별도로 임시 PostgreSQL 16을 사용한 실행에서는 통합 테스트 19개를 포함한 **PT 테스트 87개가 모두 통과**했습니다.

## 원본 수록 범위

기준 커밋 `f362fa7f115f774d8b30d3b4b7b6b0e998f6c7f6` 위에 있던 PT 일정 개선 작업 트리에서 Java 코드와 테스트를 가져왔습니다. PT 상세·삭제가 참조하는 운동 세션, 사용자·매칭 모델, 알림 이벤트 타입 등 컴파일에 필요한 의존 클래스도 함께 수록했습니다. Gradle 설정, DB 실행 스크립트, JPA 테스트용 Spring Boot 시작 설정과 문서는 쇼케이스에서 구성했습니다.

통합 테스트는 실제 JPQL, 트랜잭션 롤백, 같은 일정의 동시 변경, 기존 행에 대한 V22 SQL 적용을 확인합니다. 테스트 DB의 스키마는 Hibernate로 생성하고, Flyway 전체 이력·운영 인증·FCM 발송은 검증 범위에서 제외합니다. 운영 배포 상태와는 별개의 로컬 검증입니다. [테스트별 범위](docs/PT_SCHEDULE_VALIDATION.md#테스트-실행)

## 다음 사례

운동 기록의 일괄 저장 트랜잭션과 커밋 후 알림 → 음식 검색의 커서 페이징과 PostgreSQL 실행계획 비교 순서로 수록합니다.
