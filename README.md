# Linkfit Backend Showcase

링크핏의 **PT 일정 상태 전이**, **운동 기록 일괄 저장**, **음식 검색**을 원본 코드와 테스트로 살펴보는 Spring Boot 백엔드 쇼케이스입니다. 실제 커뮤니티나 운동 앱을 기동하지 않고 Java 17과 Gradle로 서비스·도메인·API 테스트를 실행할 수 있습니다. PostgreSQL 통합 테스트는 전용 임시 DB에서 실행합니다.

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

## 두 번째 사례 · 운동 기록 일괄 저장과 커밋 후 알림

앱에서 운동을 마칠 때 세션·운동·세트를 한 요청으로 전송합니다. 서버는 기록과 연결된 PT 일정·잔여 횟수를 한 트랜잭션에서 저장하고, 커밋이 끝나면 별도 스레드에서 회원 알림을 처리합니다.

| 먼저 볼 코드 | 확인할 내용 |
| --- | --- |
| [일괄 저장과 알림 흐름](docs/WORKOUT_SESSION_SYNC.md) | 요청부터 알림까지의 순서, 재현 명령, 검증 범위 |
| [WorkoutSessionController](src/main/java/com/linkfit/linkfit_web/plan/presentation/WorkoutSessionController.java) · [WorkoutSessionService](src/main/java/com/linkfit/linkfit_web/plan/application/WorkoutSessionService.java) | 중첩 요청 처리와 세션·운동·세트 저장 트랜잭션 |
| [NotificationEventListener](src/main/java/com/linkfit/linkfit_web/notification/application/NotificationEventListener.java) · [WorkoutSessionPostgresTest](src/test/java/com/linkfit/linkfit_web/plan/WorkoutSessionPostgresTest.java) | 커밋 후 인앱 저장·푸시 호출, 중간에 실패했을 때 전체 롤백 |

## 세 번째 사례 · 음식 검색의 커서 페이징과 GIN 인덱스

음식명·제조사명에서 검색어를 찾고, 응답의 마지막 ID를 다음 요청에 넘겨 페이지를 이어 갑니다. 일반 검색 결과가 없을 때 웹이 호출하는 유사 음식 API도 수록했습니다. 커서·유사 검색의 동작 검증과 GIN 적용 전후의 실행계획 비교는 별도 명령으로 실행합니다.

| 먼저 볼 코드 | 확인할 내용 |
| --- | --- |
| [음식 검색 코드와 실행 안내](docs/FOOD_SEARCH.md) | 검색 요청, 커서 전달, `Slice`의 다음 페이지 여부와 유사 음식 후보 조회 |
| [FoodRepository](src/main/java/com/linkfit/linkfit_web/diet/domain/FoodRepository.java) · [페이징 테스트](src/test/java/com/linkfit/linkfit_web/diet/FoodSearchPostgresTest.java) | 부분 일치와 다음 페이지 경계를 PostgreSQL에서 검증 |
| [V21 마이그레이션](src/main/resources/db/migration/V21__add_pg_trgm_extension_and_gin_indexes.sql) · [실행계획 비교 SQL](scripts/sql/food-search-explain.sql) | 같은 데이터와 쿼리에서 GIN 적용 전후 계획과 버퍼 비교 |

## 직접 확인하기

저장소 루트에서 실행합니다. JDK 17이 필요합니다.

### 빠르게 검증하기

```bash
./gradlew clean build
```

`./gradlew`는 저장소가 지정한 Gradle 버전을 실행하는 Wrapper입니다. `clean`은 이전 빌드 결과를 지우고, `build`는 코드를 컴파일한 뒤 JAR 생성과 테스트를 수행합니다.

PostgreSQL 없이 프로젝트를 빌드하고 **기본 테스트 73개**를 실행합니다. 상태별 승인·거절 권한, 확정 직전의 시간·충돌·잔여 횟수 검증, 잘못된 요청과 낙관적 잠금 예외의 HTTP 응답 매핑을 확인할 수 있습니다. 운동 기록은 중첩 요청 전달과 세트 필수 값 검증을, 음식 검색은 기본 페이지 크기·커서와 유사 검색의 기본 요청 값을 확인합니다. PostgreSQL 통합 테스트는 전용 DB 설정이 없으면 건너뜁니다.

### PostgreSQL에서 통합 테스트 실행하기

macOS/Linux에서 PostgreSQL의 `initdb`, `pg_ctl`, `createdb`를 사용할 수 있다면 다음 한 줄로 실행합니다. 이 저장소는 PostgreSQL 16에서 확인했습니다.

```bash
./scripts/test-postgres.sh
```

`./scripts/test-postgres.sh`는 저장소에 포함된 셸 스크립트입니다. 새 로컬 DB를 준비하고 접속 주소를 `PT_TEST_DB_URL`로 넘긴 뒤, Gradle에서 PT 일정·운동 기록·음식 검색 테스트를 다시 실행합니다. 기존 `./scripts/test-pt-postgres.sh`도 같은 명령으로 연결됩니다.

스크립트가 전용 임시 DB를 띄우고 **기본 테스트 73개와 PostgreSQL 통합 테스트 28개, 총 101개**를 실행합니다. 같은 일정을 두 트랜잭션에서 동시에 승인·거절할 때 한쪽만 커밋되는지 확인합니다. 실제 일정 충돌 조회와 V22 SQL 적용도 확인합니다. 운동 기록은 일괄 저장·롤백·커밋 후 알림 처리를, 음식 검색은 커서 경계·다음 페이지 여부·유사도 순 후보 조회를 확인합니다. 테스트가 끝나면 스크립트가 임시 DB를 정리합니다.

`PG_BIN`은 `pg_config`가 PATH에 없거나, `pg_config --bindir`가 필요한 실행 파일을 찾지 못할 때 지정합니다. PostgreSQL이 여러 버전 설치돼 원하는 버전을 직접 선택할 때도 사용합니다. 예를 들어 Homebrew의 PostgreSQL 16을 사용하려면 다음과 같이 실행합니다.

```bash
PG_BIN=/opt/homebrew/opt/postgresql@16/bin ./scripts/test-postgres.sh
```

위 명령은 같은 101개 테스트를 실행하며, PostgreSQL의 `bin` 경로만 직접 지정합니다. 기본 포트 55439가 사용 중이면 `PT_TEST_PORT=55440 ./scripts/test-postgres.sh`처럼 바꿀 수 있습니다.

명령 앞의 `PG_BIN=…`과 `PT_TEST_PORT=…`는 해당 실행에만 적용할 설정입니다. 클래스별로 어떤 동작을 검증하는지는 [PT 테스트 실행 안내](docs/PT_SCHEDULE_VALIDATION.md#테스트-실행)에서 확인할 수 있습니다.

두 경로의 테스트 결과는 실행 후 `build/reports/tests/test/index.html`에서 확인합니다. 2026-12-10 로컬 검증에서는 기본 테스트 73개와 PostgreSQL을 포함한 전체 101개가 각각 통과했습니다.

### 음식 검색 실행계획만 비교하기

```bash
./scripts/explain-food-postgres.sh
```

`psql`로 전용 임시 DB에 합성 데이터 20만 행을 넣고, 원본 V21 적용 전후에 동일한 검색의 실행계획을 출력합니다. 음식 검색·유사 검색 테스트만 실행하려면 `./scripts/test-postgres.sh --food-only`를 사용합니다. [음식 검색 실행 안내](docs/FOOD_SEARCH.md)

## 원본 수록 범위

기준 커밋 `f362fa7f115f774d8b30d3b4b7b6b0e998f6c7f6` 위에 있던 PT 일정 개선 작업 트리에서 Java 코드와 테스트를 가져왔습니다. 기존 운동 세션 저장 서비스와 DTO에 원본 컨트롤러 및 알림 리스너를 추가했습니다. Firebase 호출 경계는 인터페이스와 테스트 대역으로 연결했습니다. 음식 검색은 원본 컨트롤러·서비스·네이티브 쿼리에서 일반·유사 검색 경로와 V21을 수록했습니다. 인기·최근 사용 음식은 제외했고, 쇼케이스의 테스트와 실행 스크립트는 별도로 구성했습니다. Gradle 설정, DB 실행 스크립트, JPA 테스트용 Spring Boot 시작 설정과 문서는 쇼케이스에서 구성했습니다.

통합 테스트는 실제 JPQL, 트랜잭션 롤백, 같은 일정의 동시 변경, 기존 행에 대한 V22 SQL 적용, 음식 검색의 커서 동작을 확인합니다. 테스트 DB의 스키마는 Hibernate로 생성하고, Flyway 전체 이력·운영 인증·FCM 발송은 검증 범위에서 제외합니다. 운영 배포 상태와는 별개의 로컬 검증입니다. [테스트별 범위](docs/PT_SCHEDULE_VALIDATION.md#테스트-실행)
