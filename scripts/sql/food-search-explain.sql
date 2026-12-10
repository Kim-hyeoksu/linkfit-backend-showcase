\echo 'PostgreSQL 및 실행 환경'
SELECT version();
SELECT datcollate, datctype FROM pg_database WHERE datname = current_database();
SET max_parallel_workers_per_gather = 0;
SET jit = off;

CREATE TABLE foods (
    id bigint PRIMARY KEY,
    food_name text NOT NULL,
    maker_name text
);
CREATE INDEX idx_food_name ON foods (food_name);
CREATE INDEX idx_maker_name ON foods (maker_name);

INSERT INTO foods (id, food_name, maker_name)
SELECT id,
       CASE WHEN id % 1000 = 0 THEN 'Whey Protein ' ELSE 'Food ' END || id,
       CASE WHEN id % 1200 = 0 THEN 'Protein Factory' ELSE 'Maker ' || (id % 500) END
FROM generate_series(1, 200000) AS series(id);

ANALYZE foods;
SELECT count(*) AS fixture_rows,
       count(*) FILTER (
           WHERE id < 150001 AND (food_name ILIKE '%protein%' OR maker_name ILIKE '%protein%')
       ) AS matching_rows_before_cursor
FROM foods;

-- 고정 검색어, 커서 및 페이지 크기
CREATE TEMP VIEW food_search_page AS
SELECT * FROM foods f
WHERE (f.food_name ILIKE CONCAT('%', 'protein', '%') OR f.maker_name ILIKE CONCAT('%', 'protein', '%'))
  AND (150001::bigint IS NULL OR f.id < 150001::bigint)
ORDER BY f.id DESC
LIMIT 21;

CREATE TEMP TABLE before_index AS SELECT * FROM food_search_page;
\echo 'V21 적용 전'
EXPLAIN (ANALYZE, BUFFERS) SELECT * FROM food_search_page;

\ir ../../src/main/resources/db/migration/V21__add_pg_trgm_extension_and_gin_indexes.sql
ANALYZE foods;

CREATE TEMP TABLE after_index AS SELECT * FROM food_search_page;
\echo 'V21 적용 후'
EXPLAIN (ANALYZE, BUFFERS) SELECT * FROM food_search_page;

DO $$
BEGIN
    IF (SELECT count(*) FROM before_index) <> 21
       OR (SELECT array_agg(id ORDER BY id DESC) FROM before_index)
          IS DISTINCT FROM (SELECT array_agg(id ORDER BY id DESC) FROM after_index) THEN
        RAISE EXCEPTION '인덱스 적용 전후의 조회 결과가 다릅니다.';
    END IF;
END;
$$;

SELECT count(*) AS same_page_rows, max(id) AS first_id, min(id) AS last_fetched_id FROM after_index;
