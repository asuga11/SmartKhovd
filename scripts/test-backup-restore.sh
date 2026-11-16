#!/usr/bin/env bash
set -euo pipefail

# Exercises failure recovery/refusal using a fake Docker executable; never touches a real container.
root=$(pwd)
mkdir -p output
fixture=$(mktemp -d "$root/output/backup-script-test-XXXXXXXX")
mkdir -p "$fixture/bin" "$fixture/uploads"
printf 'attachment\n' > "$fixture/uploads/example.txt"
export DOCKER_TEST_FIXTURE="$fixture"
export DOCKER_TEST_RUNNING=true
export DOCKER_TEST_FAIL_DUMP=false
export DOCKER_TEST_TABLES=0
export COMPOSE_PROJECT_NAME=erp-restore-test
cat > "$fixture/bin/docker" <<'DOCKER'
#!/usr/bin/env bash
set -euo pipefail
printf '%s\n' "$*" >> "$DOCKER_TEST_FIXTURE/calls"
case "$*" in
  'compose ps --status running -q backend')
    if [ "$DOCKER_TEST_RUNNING" = true ]; then echo test-backend; fi ;;
  'compose stop backend'|'compose start backend') ;;
  *mysqldump*)
    if [ "$DOCKER_TEST_FAIL_DUMP" = true ]; then exit 9; fi
    printf 'CREATE TABLE sample(id BIGINT);\n' ;;
  *information_schema.tables*) printf '%s\n' "$DOCKER_TEST_TABLES" ;;
  *'-czf -'*) tar -czf - -C "$DOCKER_TEST_FIXTURE/uploads" . ;;
  *'-xzf -'*) cat > /dev/null ;;
  *'exec mysql'*) cat > /dev/null ;;
  *'test -z'*) ;;
  *) echo "Unexpected Docker test call: $*" >&2; exit 8 ;;
esac
DOCKER
chmod +x "$fixture/bin/docker"
export PATH="$fixture/bin:$PATH"

bash scripts/backup.sh "$fixture/success" > "$fixture/success.log"
bundle=$(find "$fixture/success" -name COMPLETE -print)
test -n "$bundle"
bundle=$(dirname "$bundle")
grep -q '^compose stop backend$' "$fixture/calls"
grep -q '^compose start backend$' "$fixture/calls"
(cd "$bundle" && sha256sum -c SHA256SUMS)

: > "$fixture/calls"
export DOCKER_TEST_FAIL_DUMP=true
if bash scripts/backup.sh "$fixture/failure" > "$fixture/failure.log" 2>&1; then
  echo 'Expected failed backup' >&2; exit 1
fi
grep -q '^compose start backend$' "$fixture/calls"
test -z "$(find "$fixture/failure" -name COMPLETE -print)"

: > "$fixture/calls"
export DOCKER_TEST_FAIL_DUMP=false
export DOCKER_TEST_RUNNING=false
bash scripts/backup.sh "$fixture/stopped" > "$fixture/stopped.log"
if grep -q '^compose start backend$' "$fixture/calls"; then
  echo 'Started a previously stopped backend' >&2; exit 1
fi

: > "$fixture/calls"
export DOCKER_TEST_TABLES=1
if bash scripts/restore.sh "$bundle" > "$fixture/nonempty.log" 2>&1; then
  echo 'Restored into a nonempty database' >&2; exit 1
fi
if grep -Fq 'exec mysql -uroot "$MYSQL_DATABASE"' "$fixture/calls"; then
  echo 'Imported SQL before verifying the target' >&2; exit 1
fi

export DOCKER_TEST_TABLES=0
bash scripts/restore.sh "$bundle" > "$fixture/restore.log"
printf '\ncorruption\n' >> "$bundle/database.sql"
: > "$fixture/calls"
if bash scripts/restore.sh "$bundle" > "$fixture/corrupt.log" 2>&1; then
  echo 'Accepted corrupt backup' >&2; exit 1
fi
test ! -s "$fixture/calls"
echo "Backup recovery/refusal checks passed. Evidence: $fixture"
