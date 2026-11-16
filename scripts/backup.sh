#!/usr/bin/env bash
set -euo pipefail
umask 077

# Run from the repository root. A brief write outage keeps DB and files consistent.
destination=${1:?Usage: bash scripts/backup.sh BACKUP_DIRECTORY}
mkdir -p -- "$destination"
destination=$(cd -- "$destination" && pwd)
bundle="$destination/erp-$(date -u +%Y%m%dT%H%M%SZ)-$$"
mkdir -- "$bundle"
restart_backend=false
finish() {
  status=$?
  trap - EXIT
  if [ "$restart_backend" = true ]; then
    if ! docker compose start backend; then
      echo 'Backend restart failed; run docker compose start backend.' >&2
      status=1
    fi
  fi
  if [ "$status" -ne 0 ]; then
    echo "Backup failed; incomplete bundle retained at $bundle. Do not restore it." >&2
  fi
  exit "$status"
}
trap finish EXIT

# Do not start a backend that was already stopped before the backup.
if [ -n "$(docker compose ps --status running -q backend)" ]; then
  restart_backend=true
  docker compose stop backend
fi
docker compose exec -T mysql sh -eu -c '
  export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
  exec mysqldump -uroot --single-transaction --routines --triggers --events --hex-blob --no-tablespaces --set-gtid-purged=OFF "$MYSQL_DATABASE"
' > "$bundle/database.sql"
docker compose run --rm --no-deps -T --entrypoint tar backend -czf - -C /app/uploads . > "$bundle/uploads.tar.gz"
test -s "$bundle/database.sql"
gzip -t "$bundle/uploads.tar.gz"
git rev-parse HEAD > "$bundle/source-commit.txt" 2>/dev/null || printf 'unavailable\n' > "$bundle/source-commit.txt"
(cd -- "$bundle" && sha256sum database.sql uploads.tar.gz source-commit.txt > SHA256SUMS)
printf 'Backup format: 1\nUTC: %s\n' "$(date -u +%FT%TZ)" > "$bundle/COMPLETE"
printf 'Backup complete: %s\n' "$bundle"
