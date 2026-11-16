# Local and Ubuntu deployment

Run commands below from the repository root. Packages under `release/` are historical snapshots; build the current `ajil/` and `backend/` source to deploy the latest UI and attachment changes.

## Current server-IP restriction

The standard frontend production build targets `erp.smartkhovd.mn` and uses the same-origin `/api/v1` proxy. Development and the IP-hosted Docker build use `http://167.86.123.165:8080/api/v1` by default. The Docker build accepts only hostname `167.86.123.165` by default. Override the hostname and API URL at build time with `VITE_ALLOWED_HOST` and `VITE_API_URL`. Local development can override the API in `.env.development.local`.

Current source Compose publishes only the frontend port on `${APP_BIND_IP:-167.86.123.165}`. Its MySQL and backend remain internal; the default frontend API points to the separately reachable server on port 8080. Deploy the current frontend and backend together for the cancellation and report-preview features. Historical release artifacts are unchanged. The remote server has not been modified automatically.

## Public domain erp.smartkhovd.mn

Build from the current frontend source. The defaults in `ajil/.env.production` target the public domain.

```bash
cd ajil
npm ci
npm run build
```

Publish the full `dist/` directory under the public Nginx document root. Set `APP_ALLOWED_HOSTS=erp.smartkhovd.mn`, `CORS_ALLOWED_ORIGINS=https://erp.smartkhovd.mn`, and `APP_PUBLIC_BASE_URL=/files` in the backend environment and restart the backend.

For host Nginx, the [domain vhost](../release/domain-erp-smartkhovd-mn-20261109/erp.smartkhovd.mn.conf) shows the existing proxy layout. Its upstream assumes the backend listens on `127.0.0.1:8080`. Keep the `/api/` and `/files/` proxy locations, and serve other requests with `try_files $uri $uri/ =404;`. Serve both `/index.html` and `/app.html` with `Cache-Control: no-cache`. A Compose deployment needs the build arguments and the frontend Nginx host name set to the public domain, with TLS terminated on the public proxy.

Point the domain's DNS to the public proxy and allow inbound ports 80 and 443. With host Nginx and Certbot installed, enable HTTPS and test renewal.

```bash
sudo nginx -t
sudo systemctl reload nginx
sudo certbot --nginx -d erp.smartkhovd.mn --redirect
sudo certbot renew --dry-run
```

Check the HTTP redirect, HTTPS home page, ERP login, and a protected attachment through the public domain. The home page is the only URL in `sitemap.xml`. Confirm that it returns 200 at `https://erp.smartkhovd.mn/sitemap.xml` before submitting it in Google Search Console. The ERP entry point declares `noindex`.

## Prepared server release (2026-11-05)

The ready-built package is `release/server-20261105.zip`. Extract it on a Linux server and follow its README: `sh configure.sh http://SERVER_IP:8088 admin`, then `sh deploy.sh`. It contains the tested Java 21 executable JAR and frontend built with `/api/v1`, so Maven/Node are not needed on the server. Secrets are generated on the server; no production `.env` is included.

Verified locally: all 66 backend tests on Java 21, 30 frontend tests, production builds, and 16 production-profile smoke checks against a separate MySQL 8.0.45 database, including empty-schema migrations and restart. Docker is unavailable on the preparation machine, so Docker image builds, Nginx runtime validation, and MySQL 8.4 container startup remain server-side checks. `deploy.sh` checks configuration and waits for container health.

## Local Docker Compose

1. Copy `.env.example` to `.env` and replace every password and JWT secret with unique values. Use separate random secrets for access and refresh tokens.
2. Start the stack with `docker compose up --build -d`.
3. By default open `http://167.86.123.165:8088` on the configured server. This is an IP-restricted deployment; for local Docker smoke testing, use a Compose override to bind localhost and align the frontend build host, Nginx server_name and APP_ALLOWED_HOSTS. For ordinary local development use the README's Vite/backend instructions.
4. The initial administrator is created from `ADMIN_USERNAME` and `ADMIN_PASSWORD`. Choose a unique strong password before the first start. Administrators and ERP users can change their own password from Profile by supplying the current password; new passwords require at least 8 characters and no more than 72 UTF-8 bytes.

Do not commit `.env`. The frontend is served by Nginx, which forwards `/api` and `/files` to the backend. For a public deployment, terminate TLS at Nginx or a trusted load balancer and set `CORS_ALLOWED_ORIGINS` and `APP_PUBLIC_BASE_URL` to the real HTTPS origin.

## Ubuntu Server

Install Docker Engine and the Compose plugin using Docker's official Ubuntu instructions. Copy the repository to the server, create `.env` with production secrets, then run `docker compose up --build -d`. Restrict inbound traffic to the TLS proxy and SSH; do not publish MySQL or the backend directly. Configure automated security updates and monitor container health and logs.

## Database backup and restore

Back up MySQL regularly to encrypted off-host storage. For a one-off logical backup, execute `mysqldump` inside the database container and write its output to a protected backup location. Keep encryption keys separate from backups, set a retention policy, and periodically test restores into a separate database. A Docker volume is persistence, not a backup.

## Current limitations

This compose setup covers React, Spring Boot and MySQL. Jobs, requests, work categories, files, departments and activity logs are tenant-scoped and covered by H2 isolation tests. Empty-schema production migrations were also tested on MySQL 8.0.45. Existing legacy rows assigned by V19 must be checked against their real organization before migrating a database with real data. Docker/MySQL 8.4 runtime verification remains a server-side check. Mail delivery, reset-password/email-verification flows and production rate limiting are not configured application features.

`APP_PUBLIC_BASE_URL` is forwarded to the backend and defaults to `/files` for same-origin deployments. Tokens currently use frontend sessionStorage; refresh cookies are not implemented. The application startup initializer creates the configured administrator, and repairs that configured account's administrator role/active state when it already exists.
