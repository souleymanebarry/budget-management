#!/usr/bin/env bash
# Dumps the local PostgreSQL database (compose.yaml) to a directory outside the repository.
# The local database holds real bank history: dumps must never be committed.
#
# Usage: scripts/backup-local-db.sh
#   BACKUP_DIR   destination directory (default: ~/Documents/myApp)
#   BACKUP_KEEP  number of dumps to keep (default: 30)
set -euo pipefail

BACKEND_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKUP_DIR="${BACKUP_DIR:-$HOME/Documents/myApp}"
BACKUP_KEEP="${BACKUP_KEEP:-30}"

case "$(realpath -m "$BACKUP_DIR")/" in
  "$(git -C "$BACKEND_DIR" rev-parse --show-toplevel)"/*)
    echo "BACKUP_DIR must be outside the repository" >&2
    exit 1
    ;;
esac

umask 077
mkdir -p "$BACKUP_DIR"

target="$BACKUP_DIR/budget-$(date +%Y%m%d-%H%M%S).dump"
# Written under a temporary name first: an interrupted dump never looks like a valid backup.
docker compose -f "$BACKEND_DIR/compose.yaml" exec -T postgres \
  pg_dump --username=budget --format=custom --compress=9 budget > "$target.partial"
mv "$target.partial" "$target"
echo "Backup written: $target ($(du -h "$target" | cut -f1))"

# Keeps only the most recent dumps.
ls -1t "$BACKUP_DIR"/budget-*.dump | tail -n +"$((BACKUP_KEEP + 1))" | while read -r old; do
  rm -f -- "$old"
  echo "Removed old backup: $old"
done
