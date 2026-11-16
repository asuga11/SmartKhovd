# Modernization Plan: Unified ERP Full Blueprint

**Project**: Unified ERP

---

## Technical Framework

- **Language**: Java 21 / TypeScript
- **Framework**: Spring Boot 3, Spring Security, Spring Data JPA
- **Frontend**: React/Vite currently using JavaScript/JSX; target TypeScript with Tailwind/shadcn/ui
- **Build Tool**: Maven Wrapper, npm
- **Database**: MySQL 8, Flyway, Spring Data JPA
- **Key Dependencies**: JJWT, Spring Validation, Actuator, Docker/Nginx

---

## Overview

This plan completes the full Unified ERP blueprint and preserves existing jobs, requests, departments, users, authentication, workspace switching, files, and activity behavior while correcting the identified modernization gaps.

The implementation follows a security-first modular-monolith sequence:

- Establish tenant isolation at the schema, service, repository, cache, and background-job boundaries.
- Secure authentication, workspace membership, roles, permissions, invitations, and audit behavior.
- Align and integrate the React frontend, including TypeScript providers, routes, workspace state, and permission-aware navigation.
- Complete the organization, club, HR, finance, project, inventory, document, event, report, notification, module, and subscription capabilities required by the blueprint.
- Harden configuration, storage, observability, dependencies, builds, and deployment readiness.
- Verify tenant isolation and behavior with integration, security, backup/restore, and deployment checks.

The plan treats the assessment's database and tenant-isolation gaps as blockers, not optional cleanup. Parent organizations are not granted implicit child-club access.

---

## Migration Impact Summary

| Application | Original Service | New Target | Authentication | Comments |
|---|---|---|---|---|
| Unified ERP backend | Spring Boot/MySQL/JWT | Supported Spring Boot/Java 21/MySQL 8 | JWT/refresh rotation and permission checks | Tenant-isolated modular monolith |
| Unified ERP frontend | React/Vite JavaScript | React/Vite TypeScript/shadcn | Secure session policy and workspace context | Permission and module aware UI |
| Tenant data | Shared schema without legacy tenant scope | Shared schema with tenant_id boundaries | Active membership enforcement | Migration-safe, forward-only Flyway |
| File storage | Local/container filesystem assumptions | Environment-managed object/file storage | Protected upload/download flow | MIME, size, and content checks |
| Runtime configuration | Local properties and hardcoded values | Environment/profile/secret configuration | Least-privilege credentials | No production secrets in source |
| Deployment | Docker Compose/local Nginx | Containerized and Azure-ready deployment | Managed identity where supported | TLS, health, metrics, logs, CI/CD |

---

## Scope and Evidence

The implementation plan combines:

- Full authoritative blueprint requirements from `C:\Users\admin\Downloads\Unified_ERP_Development_Blueprint.docx`.
- Java AppCAT findings from `.github/modernize/assessment/reports/report-20261101184148/report.json`.
- Repository evidence from `repository-assessment.md` and `frontend-assessment.md`.

Key assessment findings addressed:

- Spring Boot/Spring framework and dependency modernization.
- Restricted/local configuration, hardcoded URLs, localhost/JDBC, credentials, and file-system assumptions.
- Database/JPA migration compatibility, local MySQL use, and forward-only schema management.
- Authentication and Java-version findings.
- Incomplete tenant isolation for legacy jobs, requests, departments, tags, files, and activity-log data.
- Missing frontend TypeScript, shadcn/Tailwind alignment, test coverage, and environment-driven API configuration.
- Missing tenant-isolation integration evidence, CI configuration, backup/restore evidence, and production TLS/deployment configuration.

---

## Delivery Constraints

- Preserve existing behavior unless the blueprint or assessment requires a correction.
- Make complete surgical changes and avoid unrelated rewrites.
- Enforce tenant scope in controllers, services, repositories, caches, files, scheduled work, and cross-module operations.
- Never trust a client-supplied tenant identifier; membership and active workspace determine server context.
- Use forward-only Flyway migrations and `ddl-auto=validate`.
- Use DECIMAL for financial values, auditable reversal/void behavior, and no financial hard delete.
- Keep security boundaries on the backend even when navigation and route guards improve the frontend UX.
- Token, password, invitation, refresh, and secret values remain non-public and are hashed or protected as required.

## Open Questions & Questionnaire

- [x] Q: Should deployment planning proceed without user approvals? → A: Yes; this is headless planning only.
- [x] Q: Which blueprint scope is authoritative? → A: The complete Unified ERP blueprint, assessment findings, and repository evidence.
- [x] Q: Is integration testing in scope? → A: Yes; cross-tenant and module integration verification are mandatory.
- [x] Q: Is infrastructure/deployment configuration in scope? → A: Yes; production hardening and deployment-readiness tasks are included.
