#!/usr/bin/env bash
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
source "$root/scripts/lib/temp-postgres.sh"

filters=(--tests '*PtSchedule*Test' --tests '*WorkoutSession*Test' --tests '*FoodSearch*Test')
if [[ "${1:-}" == "--food-only" ]]; then
    filters=(--tests '*FoodSearch*Test')
    shift
fi

cd "$root"
with_temp_postgres ./gradlew test --rerun "${filters[@]}" "$@"
