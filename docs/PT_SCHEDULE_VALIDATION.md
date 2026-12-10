# PT 일정 검증과 테스트

## 상태와 권한

| 작업 | 주체 | 기존 상태 | 결과 |
| --- | --- | --- | --- |
| 신청 | 수락된 매칭의 회원 | 신규 | REQUESTED |
| 직접 등록 | 수락된 매칭의 트레이너 | 신규 | SCHEDULED |
| 승인 | 해당 트레이너 | REQUESTED | SCHEDULED |
| 재제안 | 해당 트레이너 | REQUESTED | RE_PROPOSED |
| 재제안 수락 | 해당 회원 | RE_PROPOSED | 제안 시간을 반영한 SCHEDULED |
| 거절·철회 | 일정 당사자 | REQUESTED, RE_PROPOSED | REJECTED |
| 일반 수정 | 해당 트레이너 | SCHEDULED | 날짜·시간 변경 |
| 만료 | 시스템 | REQUESTED, RE_PROPOSED | EXPIRED |

승인·재제안·수락·일반 수정은 현재도 수락된 매칭이어야 한다. 거절·철회는 매칭 종료 후에도 당사자가 유효한 대기 요청을 정리할 수 있다. 완료 일정 삭제 시 횟수 복구 등 기존 삭제 동작은 유지한다.

## 시간과 예약 정책

- 한국 시간의 `Clock`을 주입하며 각 변경 요청에서 현재 시각을 한 번 읽는다.
- 날짜·시작·종료 시각은 필수이며 시작 < 종료, 시작 일시 > 현재 일시여야 한다.
- RE_PROPOSED는 제안 시간을 점유하고 원래 신청 시간은 해제한다.
- 겹침은 `기존 시작 < 신규 종료 && 기존 종료 > 신규 시작`으로 판단한다. 연속 예약은 허용한다.
- 트레이너 또는 회원이 같으면 충돌 대상으로 판단한다. 수정·확정 시 자기 자신은 제외한다.
- 일괄 요청 내부의 겹침도 저장 전에 검사한다.
- 잔여 횟수는 트레이너·회원 쌍별로 유효한 대기 요청과 미완료 확정 일정의 합에 적용한다. 완료 시 차감되는 구조이므로 COMPLETED는 예약 횟수에서 제외한다.
- 잔여 횟수가 null이면 기존처럼 횟수 제한을 적용하지 않는다.
- DB에서 아직 EXPIRED로 바뀌지 않았어도 시작 시각이 지난 대기 요청은 충돌·횟수 계산에서 제외한다.

## 만료와 동시 변경

변경 API는 목록 조회와 관계없이 만료를 확인한다. 만료된 요청을 거부하는 트랜잭션에서는 상태를 변경하지 않는다. 별도의 매분 스케줄러와 기존 대기 목록 조회에서 만료 상태를 저장하고 커밋 후 알림을 처리한다.

`PtSchedule.version`의 낙관적 잠금은 같은 일정의 승인·거절·만료가 서로 덮어쓰는 것을 방지한다. 충돌한 HTTP 요청은 409를 반환한다. 일괄 만료 트랜잭션에 충돌이 발생하면 롤백되고 다음 실행에서 다시 검사한다.

서로 다른 신규 일정의 동시 생성 및 잔여 횟수 초과 경쟁은 이 버전 검사로 방지되지 않는다. 사용자·매칭 단위 잠금 또는 DB 제약을 별도로 설계해야 한다.

## 마이그레이션

배포 시 Flyway의 `V22__add_pt_schedule_version.sql` 적용이 필요하다. 기존 일정의 버전은 0으로 초기화한다. 이번 PostgreSQL 테스트는 기존 행에 해당 SQL을 적용하는 것을 검증하며, V1부터의 전체 Flyway 이력을 재현하는 테스트는 아니다.

## 테스트 실행

### 빠르게 검증하기

저장소 루트에서 JDK 17로 실행한다.

```bash
./gradlew clean build
```

`./gradlew`는 저장소의 Gradle Wrapper를 실행한다. `clean`은 이전 `build/` 산출물을 지운다. `build`는 소스를 컴파일하고 JAR 생성과 검증을 수행한다. 전용 DB 설정 없이 실행하면 서비스·도메인·컨트롤러 테스트 68개로 PT 규칙과 API 응답을 검증할 수 있다. 이 명령은 다른 사례의 기본 테스트도 함께 실행한다.

JAR 생성까지 할 필요 없이 PT 기본 테스트만 실행하려면 다음 명령을 쓴다.

```bash
./gradlew test --tests '*PtScheduleServiceTest' --tests '*PtScheduleDomainTest' --tests '*PtScheduleControllerTest'
```

- `test`는 테스트 실행에 필요한 소스를 컴파일하고 테스트 태스크를 실행한다.
- `--tests`는 뒤에 오는 클래스 이름 패턴으로 실행 대상을 고른다. 세 번 지정했으므로 서비스·도메인·컨트롤러 테스트가 각각 포함된다.
- 패턴 앞의 `*`는 클래스 이름 앞의 패키지 경로가 달라도 매치하도록 하는 Gradle의 와일드카드다. 작은따옴표는 셸이 `*`를 파일 경로로 확장하지 않도록 한다.

| 실행 대상 | 확인할 수 있는 기능 |
| --- | --- |
| `PtScheduleServiceTest` | 매칭이 종료된 회원의 신청을 승인할 수 없는지, 확정 직전에 다른 일정과의 시간 겹침과 잔여 횟수를 다시 검사하는지 확인한다. |
| `PtScheduleDomainTest` | 신청 상태에서만 승인할 수 있는지, 대기 상태인 일정만 거절할 수 있는지처럼 일정 객체의 상태 전이 규칙을 확인한다. |
| `PtScheduleControllerTest` | 인증된 사용자 ID가 서비스로 전달되는지, 필수 값이 빠지면 HTTP 400을 반환하는지, 낙관적 잠금 예외를 HTTP 409로 매핑하는지 확인한다. |

컨트롤러 테스트는 독립 MockMvc로 실행하므로 운영 Security 필터 체인은 별도 검증 범위다.

### PostgreSQL에서 동시 변경 재현하기

```bash
./scripts/test-pt-postgres.sh
```

이 스크립트는 설치된 PostgreSQL 도구로 로컬 임시 DB를 시작하고, 테스트에 사용할 접속 주소를 `PT_TEST_DB_URL`로 설정한다. 내부에서 `./gradlew test --rerun --tests '*PtSchedule*Test' --tests '*WorkoutSession*Test' --tests '*FoodSearch*Test'`를 실행한다. `--rerun`은 이전 테스트 결과가 있어도 새 DB에서 테스트 태스크를 다시 실행하게 한다. `'*PtSchedule*Test'` 패턴은 위의 세 클래스와 `PtSchedulePostgresTest`를 함께 선택한다.

공용 스크립트는 PT 일정 테스트 87개, [운동 기록 테스트 6개](WORKOUT_SESSION_SYNC.md), [음식 검색 테스트 8개](FOOD_SEARCH.md)를 함께 실행한다. `PtSchedulePostgresTest`에서 두 트랜잭션이 같은 일정 행을 읽은 뒤 하나는 승인, 다른 하나는 거절하도록 한다. **한쪽만 커밋되고 다른 쪽은 버전 충돌이 발생하는지** 확인한다. 실제 JPQL 충돌 조회와 제안 시간 점유, 예약 횟수 범위, 롤백과 커밋 후 이벤트, 기존 행의 V22 SQL 적용도 검증한다.

스크립트는 기본적으로 PATH의 `pg_config --bindir`로 실행 파일 위치를 찾는다. `pg_config`가 없거나 그 경로에 `initdb`, `pg_ctl`, `createdb`가 없으면 `PG_BIN`에 PostgreSQL 설치 경로의 `bin` 디렉터리를 지정한다. 여러 버전 중 특정 버전을 선택할 때도 쓸 수 있다.

```bash
PG_BIN=/opt/homebrew/opt/postgresql@16/bin ./scripts/test-pt-postgres.sh
```

명령 앞의 `PG_BIN=…`는 이 스크립트를 실행하는 동안 사용할 PostgreSQL 도구 디렉터리를 지정한다. 위 경로는 macOS Homebrew의 PostgreSQL 16 예시다. 다른 환경에서는 설치 경로에 맞게 바꾼다. 테스트는 Hibernate가 생성한 전용 DB 스키마에서 실행한다. 운영 DB와 FCM 전송은 별도 검증 범위다. [실행 환경 안내](../README.md#postgresql에서-통합-테스트-실행하기)

## 테스트 결과를 읽는 방법

쇼케이스에 수록된 PT 테스트는 서비스 46개, 도메인 12개, 컨트롤러 10개, PostgreSQL 통합 19개로 구성된다. 포트폴리오의 전체 102개는 원본 앱의 기존 테스트를 포함한 집계다. 이 쇼케이스에서 재현하는 PT 사례는 87개이며, 원본 앱 전체 테스트는 여기서 실행하지 않는다.
