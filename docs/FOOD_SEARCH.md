# 음식 검색의 커서 페이징과 GIN 인덱스

음식명 또는 제조사명에 검색어가 포함된 항목을 조회한다. ID 내림차순으로 다음 페이지를 이어 가고, PostgreSQL의 `pg_trgm` GIN 인덱스로 부분 일치 후보를 찾을 수 있게 했다. 일반 검색이 끝난 뒤 결과가 비면 웹에서 별도 유사 음식 API를 호출한다.

## 구현 보기

| 코드 | 확인할 내용 |
| --- | --- |
| [FoodController](../src/main/java/com/linkfit/linkfit_web/diet/presentation/FoodController.java) | `GET /api/foods/search`의 `keyword`, 선택 입력 `lastFoodId`, 기본 페이지 크기 20, `GET /api/foods/similar`의 기본 유사도 기준과 건수 |
| [FoodService](../src/main/java/com/linkfit/linkfit_web/diet/application/FoodService.java) | 요청 크기보다 하나 더 조회하고, 초과 행을 응답에서 빼면서 `Slice`의 다음 페이지 여부 결정, 유사 음식 DTO 매핑 |
| [FoodRepository](../src/main/java/com/linkfit/linkfit_web/diet/domain/FoodRepository.java) | 음식명·제조사명 `ILIKE`, `id < lastFoodId`, `ORDER BY id DESC`, `LIMIT`, 유사 검색의 `%` 연산자와 `similarity` 내림차순 |
| [V21 마이그레이션](../src/main/resources/db/migration/V21__add_pg_trgm_extension_and_gin_indexes.sql) | `pg_trgm` 설치와 음식명·제조사명 각각의 GIN 인덱스 생성 |

첫 요청에는 `lastFoodId`를 생략한다. `size=2`에서 조건에 맞는 ID가 `[42, 39, 36]`이라면 서버는 3건을 확인하고 `[42, 39]`만 응답한다. 다음 요청은 같은 검색어와 `lastFoodId=39`를 보내고, 서비스는 39보다 작은 ID를 조회한다. 응답의 `last`가 `true`이면 탐색을 마친다. 이 경로는 전체 결과 건수를 집계하지 않는다.

원본의 커서 방식은 Querydsl을 사용한 커밋 `a175469`에 이미 생겼다. `f362fa7`에서는 커서 규칙을 유지하며 음식명·제조사명 검색을 네이티브 쿼리로 실행하고 V21을 추가했다. 쇼케이스는 최신 일반·유사 검색 경로를 발췌했다. 인기 음식과 최근 사용 음식 API는 이번 사례의 범위 밖이다.

500ms 디바운스와 빈 결과 시 유사 검색 전환은 원본 웹의 `FoodSearchModal`에서 처리한다. `useInfiniteSearchFood`는 마지막 음식 ID를 다음 요청에 넣고 `last`가 참이면 멈춘다. 백엔드 쇼케이스에서는 두 API의 응답을 각각 검증한다.

## 페이징과 유사 검색 동작 검증

DB 없이 요청 계약만 확인한다.

```bash
./gradlew test --tests '*FoodSearchControllerTest'
```

`--tests`는 지정한 클래스만 실행한다. 독립 MockMvc로 첫 요청의 기본 크기 20, 다음 요청의 커서와 크기 전달, 응답의 마지막 페이지 표시와 유사 검색의 기본 요청 값을 확인한다.

실제 PostgreSQL에서 검색 결과가 페이지 경계를 올바르게 넘는지 확인한다.

```bash
./scripts/test-postgres.sh --food-only
```

이 명령은 전용 로컬 임시 DB를 띄워 [API 테스트 3개](../src/test/java/com/linkfit/linkfit_web/diet/FoodSearchControllerTest.java)와 [통합 테스트 5개](../src/test/java/com/linkfit/linkfit_web/diet/FoodSearchPostgresTest.java)를 실행한다. 통합 테스트는 Hibernate로 생성한 스키마에서 원본 네이티브 SQL을 실행한다.

- 음식명 또는 제조사명과 대소문자 구분 없이 부분 일치한다. 두 조건을 모두 만족하는 항목도 한 번 반환하고, 페이지를 ID 내림차순으로 이어 간다.
- 첫 페이지 이후 더 큰 ID가 삽입돼도 기존 커서의 다음 페이지에 섞이지 않는다.
- 결과가 페이지 크기와 정확히 같거나 결과가 비어 있으면 다음 페이지가 없다고 응답한다.
- V21 적용 후 일반 검색에서 결과가 없는 오타를 유사 API에 보내면 유사도 순으로 후보를 반환하고 요청한 최대 건수를 지킨다.

## 인덱스 적용 전후 실행계획 비교

```bash
./scripts/explain-food-postgres.sh
```

Gradle 테스트와 별도로, `psql`이 [비교 SQL](../scripts/sql/food-search-explain.sql)을 독립적인 임시 DB에서 실행한다. `pg_trgm` 모듈을 제공하는 PostgreSQL 설치가 필요하다. PostgreSQL 실행 파일 경로는 두 명령 모두 [PG_BIN 설정](../README.md#postgresql에서-통합-테스트-실행하기)을 사용한다.

1. ID·음식명·제조사명으로 구성한 **합성 데이터 20만 행**을 삽입한다. 기본 키와 두 이름 컬럼의 기존 B-tree 인덱스를 둔 뒤 통계를 갱신한다.
2. 검색어 `protein`, 커서 `150001`, `LIMIT 21`을 고정해 `EXPLAIN (ANALYZE, BUFFERS)`를 실행한다. 각 실행계획을 수집하기 전에 같은 조회를 한 번 실행한다.
3. 원본 V21을 적용하고 통계를 갱신한 뒤 **같은 쿼리**를 다시 실행한다. 전후에 21건이 조회됐고 ID 목록이 같은지 검사한다.

### 로컬 재현 결과

PostgreSQL 16.11, macOS arm64에서 한 차례 비교했다. 커서 아래 일치 행은 250건이었고, 두 계획 모두 같은 21개 ID를 반환했다.

| 실행계획 | V21 적용 전 | V21 적용 후 |
| --- | --- | --- |
| 검색 경로 | 기본 키 역순 스캔 후 음식명·제조사명 조건 검사 | 두 GIN 인덱스 결과를 `BitmapOr`로 합친 뒤 커서 조건 적용 및 ID 정렬 |
| `Rows Removed by Filter` | 11,980행, 키워드 조건으로 제외 | 83행, 커서 조건으로 제외 |
| 실행 노드의 `shared hit` | 157 | 355 |
| `Execution Time` | 4.683ms | 0.316ms |

필터에서 제외한 행 수는 **서로 다른 조건**에 대한 값이다. 이 실행에서는 인덱스 적용 후 실행 시간이 짧았고, 공유 버퍼 적중 횟수는 늘었다. 실행계획과 시간은 검색어의 선택도, 커서, 데이터 분포와 캐시 상태에 따라 바뀐다. 위 수치는 합성 데이터로 실행한 SQL의 시간이다. 포트폴리오에 기재한 약 28만 행·`제로슈거` 검색·전후 각 10회 측정과는 데이터와 검색 조건이 다르다. 해당 측정의 원자료는 이 저장소에 포함돼 있지 않다.
