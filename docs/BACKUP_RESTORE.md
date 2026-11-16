# Backup and restore

Run these Bash scripts from the repository root with Docker Compose available. They read the existing Compose environment; database passwords are passed inside the container environment and are not printed. Backups contain private business data: use protected storage and encrypt off-host copies.

## Backup

`bash scripts/backup.sh /protected/off-host-staging`

The script briefly stops a running backend, dumps MySQL and archives the upload volume, then restarts the backend even if a backup step fails. It leaves a previously stopped backend stopped. Do not run deployments, database migrations, or other writers concurrently. A successful bundle contains SQL, uploads, source commit, SHA256SUMS and a COMPLETE marker. A failed directory is retained for diagnosis and must not be restored. A backup is complete on disk before the script restarts the backend; check the command's exit status and container health as well.

Recommended initial policy: daily backup, 14 daily copies plus 8 weekly copies off-host. Target RPO 24 hours and RTO 2 hours; measure these in a restore drill before treating them as guarantees. Restrict backup access to operators responsible for recovery.

## Isolated restore drill

1. Use a separate host or isolated checkout and a new `.env` with unique restore credentials. Set `COMPOSE_PROJECT_NAME=erp-restore-YYYYMMDD` in the shell. Use project-scoped empty volumes; do not use external production volumes or a production database URL.
2. Build the backend image from the recorded source commit. Start only the empty MySQL service: `docker compose up -d --wait mysql`.
3. Run `bash scripts/restore.sh /path/to/complete/bundle`. The script rejects a non-restore project name, a running backend, an existing database schema, existing upload files, and checksum failures. It imports only after those checks pass. These checks do not replace verifying the selected host/project/volume mappings.
4. Start the backend: `docker compose up -d --wait backend`. Start the frontend only with a local override that aligns its build host, Nginx server_name, bind IP and backend allowed hosts. Never redirect production users to the drill.
5. Verify health, sign in with an authorized restored account, open retained jobs/requests and download representative attachments. Run `database/review-tenant-ownership.sql` read-only and review any candidates with the data owner. Confirm row counts and file hashes against the backup. Record elapsed restore time and results.
6. Retain the drill evidence and archive the isolated environment according to the data retention policy. Never use a blanket volume deletion command against a production project.

Restoring SQL does not reverse a production migration in place. For rollback, first establish schema compatibility with the previous application version; otherwise recover into a separate environment from the matching DB/files backup and switch traffic after verification.

`bash scripts/test-backup-restore.sh` uses a fake Docker executable to test backup failure recovery, preserving a previously stopped backend, refusing a nonempty target and refusing corrupt backups. It does not execute real containers. These guard checks were verified locally. Docker execution, encryption/off-host scheduling, production ownership review and a complete restore drill require the deployment environment and are not claimed as locally verified.
