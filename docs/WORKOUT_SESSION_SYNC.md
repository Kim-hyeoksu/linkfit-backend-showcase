# 운동 기록 일괄 저장과 커밋 후 알림

앱에서 작성한 세션·운동·세트를 운동 종료 시 `POST /api/sessions/sync` 한 번으로 전송한다. 서버는 PT 일정이 연결된 기록의 경우 일정 상태와 잔여 횟수도 함께 반영하고, PT 기록 저장이 커밋되면 회원에게 완료 알림을 처리한다.

브라우저 로컬 저장·복원과 실패 큐 재전송은 프론트엔드 쇼케이스에서 확인한다. 이 저장소는 클라이언트에서 전송한 요청을 받은 이후의 서버 트랜잭션과 알림을 검증한다. [운동 기록 프론트엔드 사례](https://github.com/Kim-hyeoksu/linkfit-frontend-showcase/blob/main/docs/cases/SESSION_SYNC.md)

## 코드에서 확인하기

| 코드 | 확인할 내용 |
| --- | --- |
| [WorkoutSessionController](../src/main/java/com/linkfit/linkfit_web/plan/presentation/WorkoutSessionController.java) · [SyncSessionRequest](../src/main/java/com/linkfit/linkfit_web/plan/dto/SyncSessionRequest.java) | 중첩 JSON을 요청 DTO로 받고 인증 사용자 ID와 함께 서비스에 전달 |
| [WorkoutSessionService](../src/main/java/com/linkfit/linkfit_web/plan/application/WorkoutSessionService.java) | `syncSession`에서 세션·운동·세트, 플랜의 최근 완료 시각, PT 상태와 잔여 횟수를 같은 트랜잭션에서 처리 |
| [NotificationEventListener](../src/main/java/com/linkfit/linkfit_web/notification/application/NotificationEventListener.java) | `AFTER_COMMIT`과 `@Async`로 커밋 후 인앱 알림 저장과 푸시 요청 처리 |
| [WorkoutSessionControllerTest](../src/test/java/com/linkfit/linkfit_web/plan/WorkoutSessionControllerTest.java) · [WorkoutSessionPostgresTest](../src/test/java/com/linkfit/linkfit_web/plan/WorkoutSessionPostgresTest.java) | 요청 검증과 실제 PostgreSQL 트랜잭션의 커밋·롤백 확인 |

### 요청에서 알림까지

1. 컨트롤러는 플랜 ID, 시작·종료 시각, 운동과 세트 목록, 선택 사항인 PT 일정 ID를 받는다.
2. 서비스는 연결된 PT 일정이 `SCHEDULED`이면 `COMPLETED`로 바꾼다. 수락된 매칭의 잔여 횟수가 양수인 경우 1회 차감한다.
3. 세션을 저장하고 PT 일정이 연결돼 있으면 완료 이벤트를 발행한다. 이어서 운동·세트를 저장하고 플랜의 최근 완료 시각을 갱신한다.
4. 커밋에 성공하면 비동기 리스너가 인앱 알림을 저장한다. 회원이 푸시를 켜 둔 경우 저장된 알림 ID와 기록 상세 링크를 FCM 발송 경계에 넘긴다. 이후 FCM 호출 실패는 리스너에서 기록한다.
5. 두 번째 운동을 찾지 못하는 등 중간에 예외가 발생하면 앞서 저장한 세션·운동·세트와 PT 변경이 롤백된다. 앞서 발행한 이벤트도 커밋 후 리스너를 실행하지 않는다.

일괄 저장의 단위는 HTTP 요청과 서버 트랜잭션이다. 서비스는 운동과 세트를 순회하며 각 레코드를 저장한다. PT 잔여 횟수 차감은 일정 상태 전이에서만 수행되며, 완료 이벤트는 PT 일정이 연결된 저장 요청에서 발행된다. 재시도 시 세션·알림 중복 제거와 실패한 푸시 재발송은 이 코드가 제공하는 보장에 포함되지 않는다.

## 테스트 실행

### 빠르게 API 요청 검증하기

```bash
./gradlew test --tests '*WorkoutSessionControllerTest'
```

Gradle Wrapper가 `test` 태스크를 실행하고, `--tests`로 운동 기록 컨트롤러 테스트만 선택한다. PostgreSQL 없이 중첩 운동·세트가 인증 사용자 ID와 함께 서비스에 전달되고, 세트 필수 값이 빠지면 HTTP 400을 반환하는지 확인한다. 독립 MockMvc로 요청 매핑을 실행하며 운영 인증 필터는 연결하지 않는다.

### PostgreSQL에서 커밋과 롤백 확인하기

```bash
./scripts/test-pt-postgres.sh
```

스크립트가 새 PostgreSQL을 로컬에서 시작하고 접속 주소를 Gradle에 전달한 뒤 PT 일정·운동 기록·음식 검색 테스트를 실행한다. 테스트를 마치면 DB를 종료하고 임시 디렉터리를 정리한다.

`pg_config --bindir`에서 PostgreSQL 도구를 찾지 못하거나 버전을 지정하려면 명령 앞에 `PG_BIN`을 붙인다. [PostgreSQL 실행 환경 안내](../README.md#postgresql에서-통합-테스트-실행하기)

| 검증 상황 | 통합 테스트에서 확인하는 동작 |
| --- | --- |
| 정상 PT 기록 | 운동 2개와 세트 3개, 플랜 완료 시각, 일정 완료와 잔여 횟수 차감을 같은 커밋에서 확인. 커밋 전에 알림 작업이 예약되지 않고, 커밋 후 별도 스레드에서 알림이 저장되며 푸시 요청이 1회 전달됨 |
| 두 번째 운동 조회 실패 | 예외 이후 세션·운동·세트·알림 행 수와 PT 상태·잔여 횟수가 저장 전과 같고, 알림 작업이 예약되지 않음 |
| 개인 운동 | 운동 기록은 저장되고 PT 상태, 잔여 횟수, 알림에 변화가 없음 |
| 푸시 설정 끔 | 커밋 후 인앱 알림을 저장하고 푸시 요청은 보내지 않음 |

## 수록 범위

저장 서비스, 저장 모델, DTO, 컨트롤러와 알림 리스너는 운영 프로젝트의 코드를 수록했다. 쇼케이스는 실제 Firebase 설정을 포함하지 않고, 리스너가 호출하는 `FcmService`의 메서드 시그니처만 [인터페이스](../src/main/java/com/linkfit/linkfit_web/notification/application/FcmService.java)로 제공한다. 테스트는 이 경계에 Mockito 대역을 연결한다. 저장 트랜잭션, Spring 이벤트 및 인앱 알림 저장은 실제 코드로 실행하며, 기기로 푸시가 도착하는지는 검증 범위에 포함하지 않는다.
