-- pg_trgm 확장 모듈 설치 (이미 존재하는 경우 무시)
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- foods 테이블의 food_name 및 maker_name 컬럼에 GIN 트라이그램 인덱스 생성
CREATE INDEX IF NOT EXISTS idx_foods_food_name_trgm ON foods USING gin (food_name gin_trgm_ops);
CREATE INDEX IF NOT EXISTS idx_foods_maker_name_trgm ON foods USING gin (maker_name gin_trgm_ops);
