#!/usr/bin/env bash
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
source "$root/scripts/lib/temp-postgres.sh"

explain_food_search() {
    if [[ ! -x "$SHOWCASE_PG_BIN/psql" ]]; then
        echo "psql을 찾지 못했습니다. PG_BIN을 PostgreSQL 실행 파일 경로로 설정하세요." >&2
        return 1
    fi
    "$SHOWCASE_PG_BIN/psql" -X -v ON_ERROR_STOP=1 -P pager=off \
        -h 127.0.0.1 -p "$SHOWCASE_PG_PORT" -U pt_test -d linkfit_pt_test \
        -f "$root/scripts/sql/food-search-explain.sql"
}

with_temp_postgres explain_food_search
