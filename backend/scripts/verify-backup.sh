#!/usr/bin/env bash
# Restores a dump into a throwaway PostgreSQL container and compares the row count of every table
# with the local database. Prints table names and row counts only, never any row content.
#
# Usage: scripts/verify-backup.sh [dump]   (default: most recent dump in BACKUP_DIR)
#   BACKUP_DIR   directory of the dumps (default: ~/Documents/myApp)
set -euo pipefail

BACKEND_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKUP_DIR="${BACKUP_DIR:-$HOME/Documents/myApp}"
dump="${1:-$(ls -1t "$BACKUP_DIR"/budget-*.dump 2>/dev/null | head -n 1)}"
[[ -f "$dump" ]] || { echo "No dump found" >&2; exit 1; }

# Exact row count of every table of the public schema, one "table|count" line each.
COUNT_ROWS="
  select table_name || '|' || (xpath('/row/c/text()',
           query_to_xml(format('select count(*) as c from public.%I', table_name), false, true, '')))[1]::text
  from information_schema.tables
  where table_schema = 'public' and table_type = 'BASE TABLE'
  order by table_name"

container="budget-restore-check-$$"
trap 'docker rm -f "$container" > /dev/null 2>&1 || true' EXIT

# Same image and collation as compose.yaml; no published port.
docker run -d --name "$container" \
  -e POSTGRES_DB=budget -e POSTGRES_USER=budget -e POSTGRES_PASSWORD=restore-check \
  -e POSTGRES_INITDB_ARGS='--locale-provider=builtin --builtin-locale=C.UTF-8' \
  postgres:18-alpine > /dev/null

# The entrypoint restarts the server after init: wait until it accepts TCP connections.
for _ in $(seq 1 30); do
  docker exec "$container" pg_isready -h 127.0.0.1 -U budget -d budget > /dev/null 2>&1 && break
  sleep 1
done

docker exec -i "$container" pg_restore --username=budget --dbname=budget --no-owner --exit-on-error < "$dump"

restored="$(docker exec "$container" psql -U budget -d budget -At -c "$COUNT_ROWS")"
live="$(docker compose -f "$BACKEND_DIR/compose.yaml" exec -T postgres psql -U budget -d budget -At -c "$COUNT_ROWS")"

echo "Dump: $dump"
printf '%-40s %10s %10s\n' table restored live
join -t '|' -a 1 -a 2 -e '-' -o '0,1.2,2.2' <(echo "$restored") <(echo "$live") \
  | while IFS='|' read -r table r l; do printf '%-40s %10s %10s\n' "$table" "$r" "$l"; done

if [[ "$restored" == "$live" ]]; then
  echo "OK: same row counts"
else
  echo "MISMATCH: the database changed since the dump, or the restore is incomplete" >&2
  exit 1
fi
