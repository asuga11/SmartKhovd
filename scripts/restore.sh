#!/usr/bin/env bash
set -euo pipefail
umask 077

# Only restore into a separate, already-created, EMPTY Compose project.
bundle=${1:?Usage: bash scripts/restore.sh BACKUP_DIRECTORY}
bundle=$(cd -- "$bundle" && pwd)
: "${COMPOSE_PROJECT_NAME:?Set a distinct COMPOSE_PROJECT_NAME beginning with erp-restore-}"
case "$COMPOSE_PROJECT_NAME" in erp-restore-?*) ;; *) echo 'Refusing a non-restore project name.' >&2; exit 1;; esac
test -f "$bundle/COMPLETE"
(cd -- "$bundle" && sha256sum -c SHA256SUMS)
gzip -t "$bundle/uploads.tar.gz"
if [ -n "$(docker compose ps --status running -q backend)" ]; then
  echo 'Stop the target backend before restoring.' >&2
  exit 1
fi
tables=$(docker compose exec -T mysql sh -eu -c '
  export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
  exec mysql -uroot -N -B -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()" "$MYSQL_DATABASE"
')
if [ "$tables" != '0' ]; then echo 'Refusing to restore into a nonempty database.' >&2; exit 1; fi
docker compose run --rm --no-deps -T --entrypoint sh backend -eu -c '
  test -z "$(find /app/uploads -type f -print -quit)"
'
docker compose exec -T mysql sh -eu -c '
  export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
  exec mysql -uroot "$MYSQL_DATABASE"
' < "$bundle/database.sql"
docker compose run --rm --no-deps -T --entrypoint tar backend -xzf - -C /app/uploads < "$bundle/uploads.tar.gz"
echo 'Restore finished. Start the isolated stack and verify health, login, work and attachments.'
