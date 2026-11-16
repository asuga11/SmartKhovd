# Current application architecture

## Runtime and ownership

React 19 and Vite serve the frontend. Spring Boot 3.2 uses Java 21, JPA and JDBC in one application. MySQL is the production database; Flyway owns schema changes. H2 is used for integration tests.

`users` are shared platform accounts. `ten_tenants` represent independent organizations and clubs; clubs cannot be attached to organizations. `iam_memberships` link users to tenants and hold workspace role, status and inclusive expiry date. Global account details and platform roles are shared across a user's workspaces; membership status and expiry are scoped to one workspace.

## Authorization

- JWT authentication checks the signature, stored access-token state and current active account. Refresh tokens are hashed in storage, rotated under a row lock, and reuse revokes the account's sessions. Tokens are currently stored in frontend sessionStorage; refresh cookies and email verification are not implemented.
- A workspace header selects a tenant; it does not grant access. `TenantMembershipFilter` checks active, unexpired membership. A platform admin may select an active tenant only for account/registration administration; the HTTP authorization layer blocks access to customer ERP operations. When exactly one tenant is available, legacy requests without a selector can infer it.
- Workspace URLs containing a tenant ID perform service-level membership checks. Legacy jobs, requests, categories, files and activity logs use the request tenant context in their queries.
- Platform `ADMIN` uses a separate admin module at `/#admin/login` and `/platform/**` APIs. Customers use `/#erp/login` and their own ERP menus. Directors and workspace owners/admins manage their own members through the Members screen. Neither ERP member forms nor platform customer-account forms may create or assign platform `ADMIN`.
- Platform account role, workspace membership role and membership `work_role` are separate. Work-management actions use the active membership's work role; core permissions derive from system workspace roles. MySQL V28 copies each existing non-admin account role into its memberships once. Future member-profile role edits affect only the selected membership. The account role remains an initial default for newly provisioned memberships and identifies platform administrators. Assigning a department manager records a relationship and does not grant work authority.
- Direct self-join is disabled. Customers need an authorized membership addition or a valid invitation. Only platform ADMIN creates organizations/clubs; customer leadership manages departments within its own active memberships. Platform provisioning does not add the administrator to customer employee/owner memberships.

## Work management

Jobs, requests, files, activity logs and work categories carry `tenant_id`. Cross-tenant referenced IDs are rejected. Assignees must be active, unexpired members of the same tenant. Job creation can include its assignee in one transaction. Only new, unaccepted jobs can be reassigned. The assigned member must accept before changing status; confirmed jobs are immutable through status updates.

Request approval and job mutations lock the relevant row to avoid concurrent duplicate processing. A request can have one newly created linked job. Existing historical duplicates are not deleted automatically. Request comments are persisted in activity logs and returned on reload.

`departments` are legacy work categories. `org_departments` are organization structure, scoped to an organization, with an optional active member as manager. These are separate features and tables.

## Files and audit

Files live under the configured upload root; metadata is tenant-scoped. Downloads go through an authenticated API. Missing or out-of-root files return 404. Managers and the assigned member can upload to a job. New files are removed if their database transaction rolls back. User audit snapshots contain account identifiers, name, role and active state; password hashes and tokens are excluded.

## Database and delivery

New MySQL databases run V14 onward automatically. Existing pre-Flyway installations baseline at V14 and must already contain the legacy schema. V19's inferred historical tenant ownership requires a deployment-specific data review. V22/V23 add organization departments and managers. H2 V24 aligns test permission fixtures with the MySQL V20 seeds; it is test-only.

The frontend build is served by Nginx in Docker. Nginx forwards `/api` and `/files` to the backend; production configuration comes from environment variables. Historical SQL dumps and release archives are retained as reference/export artifacts, not startup inputs.

## Explicit limits

Mail delivery, password-reset and email-verification flows, full HR/finance modules, and custom tenant-role assignment UI are not complete features. Apply rate limiting and HTTPS in deployment. H2 tests do not replace a clean MySQL migration/deployment test. The repository does not automatically upgrade dependencies or rewrite historical user data.
