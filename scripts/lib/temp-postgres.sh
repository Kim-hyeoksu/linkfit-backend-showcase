#!/usr/bin/env bash

with_temp_postgres() (
    if [[ -n "${PG_BIN:-}" ]]; then
        pg_bin="$PG_BIN"
    elif command -v pg_config >/dev/null; then
        pg_bin=$(pg_config --bindir)
    else
        echo "PostgreSQL 실행 파일을 찾지 못했습니다. PG_BIN을 설정하세요." >&2
        exit 1
    fi
    port=${PT_TEST_PORT:-55439}
    if [[ ! "$port" =~ ^[0-9]{1,5}$ ]] || (( 10#$port < 1024 || 10#$port > 65535 )); then
        echo "PT_TEST_PORT는 1024~65535 사이의 포트여야 합니다." >&2
        exit 1
    fi

    port=$((10#$port))

    for command in initdb pg_ctl createdb; do
        if [[ ! -x "$pg_bin/$command" ]]; then
            echo "PostgreSQL 실행 파일을 찾지 못했습니다. PG_BIN을 설정하세요." >&2
            exit 1
        fi
    done

    temp_dir=$(mktemp -d /tmp/linkfit-pt.XXXXXX)
    data_dir="$temp_dir/data"
    started=false
    cleanup() {
        if [[ "$started" == true ]]; then
            "$pg_bin/pg_ctl" -D "$data_dir" -m fast -w stop >/dev/null
        fi
        rm -rf -- "$temp_dir"
    }
    trap cleanup EXIT

    "$pg_bin/initdb" -D "$data_dir" -U pt_test --auth-local=trust --auth-host=trust --no-locale --encoding=UTF8 >/dev/null
    if ! "$pg_bin/pg_ctl" -D "$data_dir" -l "$temp_dir/postgres.log" \
        -o "-h 127.0.0.1 -p $port -k $temp_dir" -w start; then
        cat "$temp_dir/postgres.log" >&2
        exit 1
    fi
    started=true
    "$pg_bin/createdb" -h "$temp_dir" -p "$port" -U pt_test linkfit_pt_test
    export SHOWCASE_PG_BIN="$pg_bin" SHOWCASE_PG_PORT="$port"
    export PT_TEST_DB_URL="jdbc:postgresql://127.0.0.1:$port/linkfit_pt_test"
    "$@"
)
