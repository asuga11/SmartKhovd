# API guide

Canonical prefix: `/api/v1`. Auth, workspaces, users, jobs, requests, work categories, files and logs also retain `/api` aliases. Other core routes use `/api/v1` only. Running OpenAPI: `/v3/api-docs`; Swagger UI: `/swagger-ui.html`.

Protected requests require `Authorization: Bearer <accessToken>`. Tenant-context routes additionally use `X-Workspace-ID`; the backend verifies membership. Workspace routes contain their tenant ID in the URL and validate it in the service.

React Native Expo integration: [Mobile API guide](../docs/MOBILE_API.md).

## Authentication

| Method | Path below `/api/v1` | Behavior |
|---|---|---|
| POST | `/auth/login` | Username and password; returns tokens and public profile |
| POST | `/auth/admin/login` | Platform ADMIN only; rejects customer ERP accounts |
| POST | `/auth/erp/login` | Customer ERP accounts only; rejects platform ADMIN |
| POST | `/auth/register` | Name, unique email, password; creates platform MEMBER |
| POST | `/auth/refresh` | Rotates a refresh token |
| GET | `/auth/me` | Current profile, without JWT session identifiers |
| POST | `/auth/logout`, `/auth/logout-all` | Revoke the current account's stored sessions |
| GET | `/auth/workspaces` | Available active workspaces |
| POST | `/auth/switch-workspace` | Validates a tenant ID or slug |

## Workspaces and members

Platform administration and customer ERP have separate access boundaries. ADMIN can create organizations/clubs and read registration metadata through `/platform/**`; customer accounts cannot access that namespace. ADMIN cannot access ERP jobs, requests, categories, files, activity logs, department oversight or employment/profile endpoints. The legacy `/auth/login` and admin-only `/users` endpoints remain compatible; they do not bypass area authorization.

## Platform administration

| Method | Path | Behavior |
|---|---|---|
| GET | `/platform/overview` | Counts of active organizations/clubs and customer ERP accounts; no ERP work content |
| GET / POST | `/platform/workspaces` | List customer organizations or create via multipart workspace JSON + logo; optional moduleCodes selects JOBS, REQUESTS, DEPARTMENTS, MEMBERS, REPORTS; CORE always included; omitted means all features, [] means CORE only |
| DELETE | `/platform/workspaces/{id}` | Platform ADMIN only; mark organization/club deleted, revoke memberships, retain related data and audit history; missing/deleted ID returns 404 |
| GET | `/platform/modules` | Platform ADMIN catalog for the five existing ERP features plus mandatory CORE |
| GET | `/platform/workspaces/{id}/modules` | Platform ADMIN reads saved ENABLED/DISABLED service selections for an active workspace |
| GET | `/platform/users` | Read all public account profiles without a workspace header, or filter ERP accounts by X-Workspace-ID |
| POST | `/platform/users` | Platform ADMIN creates an ERP account in the selected workspace |
| PUT | `/platform/users/{id}` | Platform ADMIN edits an ERP account globally; no workspace header needed; security changes revoke sessions; ADMIN targets/promotion forbidden |
| DELETE | `/platform/users/{id}` | Platform ADMIN soft-deletes an ERP account, removes all memberships and revokes all sessions; historical jobs/audit retained; deleted account returns 404 |

Provisioning a workspace as platform ADMIN does not create an employee/owner membership for the administrator. Existing customer leadership operates through ERP sign-in; platform ADMIN can create, edit and delete ERP users and delete workspace registrations. Platform administrator accounts are protected. Deleted accounts are omitted from the directory and account counts; V27 adds users.deleted_at.

## Customer workspaces and members

| Method | Path | Behavior |
|---|---|---|
| GET | `/workspaces`, `/workspaces/directory` | Customers see only their own active memberships; ADMIN sees platform registration metadata |
| POST | `/workspaces` | Platform ADMIN only; multipart workspace JSON plus image logo |
| POST | `/workspaces/{id}/switch` | Validates selection |
| GET | `/workspaces/{id}/overview?departmentId={departmentId}` | Organization managers' department oversight: members, jobs and requests; omit departmentId for all departments or use 0 for unassigned |
| POST | `/workspaces/{id}/join` | Disabled; platform administration does not join customer ERP as an employee |
| GET / POST | `/workspaces/{id}/members` | Managers list active members or add a registered account by email |
| POST | `/workspaces/{id}/members/new` | Create an account and membership together; optional non-admin `platformRole` and `username` |
| PUT / DELETE | `/workspaces/{id}/members/{userId}` | Edit membership role/expiry or remove membership; owners protected |
| GET | `/workspaces/{id}/members/profiles` | Non-admin managers' Users-like member list |
| GET | `/workspaces/{id}/members/me/employment` | Current ERP member's department and position; active membership required |
| PUT | `/workspaces/{id}/members/{userId}/profile` | Edit non-admin account profile and scoped membership state; cannot assign ADMIN |
| GET | `/reports/data` | REPORTS required; only returns jobs when JOBS is enabled and requests when REQUESTS is enabled; non-managers see only their assigned jobs |
| GET | `/workspaces/{id}/departments/managers` | DEPARTMENTS manager lookup; does not require MEMBERS |
| GET | `/workspaces/{id}/departments` | Active organization/club members read their own structural departments |
| POST | `/workspaces/{id}/departments` | Own organization/club leadership creates a department; platform ADMIN excluded |
| PUT / DELETE | `/workspaces/{id}/departments/{departmentId}` | Edit/delete a structural department |

Structural departments accept `code`, `name`, `description`, `isActive`, and optional `managerUserId`. The manager must be an active, unexpired member of that organization or club. Department manager selection does not change global account permissions.

Member creation and profile updates also accept optional `departmentId` and `position` (maximum 150 characters). A department must belong to the same workspace and be active for a new assignment. Existing assignments to an inactive department may be retained. Profile responses include `departmentId`, `departmentName`, and `position`; these values are membership-specific. Deleting a department clears the member's department link and preserves the position.

Organization oversight requires an active membership with DIRECTOR role or ORG_OWNER/ORG_ADMIN membership. Platform ADMIN is excluded from this customer ERP endpoint. Foreign department selections are rejected. Jobs follow their assigned employee's current structural department; requests follow their author's current structural department. Jobs without an assignee are unassigned. Work-category `departmentId` on jobs/requests is separate from this structural department filter. Employee counts include active, unexpired memberships; historical work remains visible even if an employee's membership expires.

`/users` CRUD is for platform admins and uses the selected workspace. Account profile/password/role are shared identity fields; removing a member or changing membership state affects the selected workspace only.

## Work features

| Method | Path | Behavior |
|---|---|---|
| GET | `/jobs`, `/jobs/{id}`, `/jobs/by-code/{code}`, `/jobs/search` | Tenant-scoped job reads/search |
| GET | `/jobs/my` | Assigned or created jobs; optional `from`, `to` |
| GET | `/jobs/assignees` | Active tenant members; DIRECTOR/SUPPORTER |
| POST | `/jobs` | Create, optionally assign in the same transaction; DIRECTOR/SUPPORTER |
| POST | `/jobs/bulk` | Create one independent job per distinct active recipient; body `{job, assignedUserIds, assignedDepartmentIds}`; DIRECTOR/SUPPORTER; departments require DEPARTMENTS; up to 500 recipients; all jobs are created in one transaction |
| GET | `/work-plans` | List saved plans and their tenant-scoped jobs; DIRECTOR/SUPPORTER |
| POST | `/work-plans` | Create a titled plan with 1–30 jobs in one transaction; DIRECTOR/SUPPORTER; each job can have a due date, work category, assignee, and important flag |
| PATCH | `/jobs/{id}/assign` | Assign a new, unaccepted job; DIRECTOR/SUPPORTER |
| PATCH | `/jobs/{id}/accept`, `/jobs/{id}/status` | Assigned member accepts/updates; status requires acceptance |
| PATCH | `/jobs/{id}/confirm` | Confirm completed job; DIRECTOR |
| GET / POST | `/requests` | List/create requests; creation SUPPORTER |
| GET | `/requests/{id}` | Includes files and persisted comments |
| PATCH | `/requests/{id}/accept`, `/requests/{id}/reject` | Process NEW requests; DIRECTOR |
| POST | `/requests/{id}/comments` | Persist a comment |
| GET / POST / PUT / DELETE | `/departments` and `/departments/{id}` | Legacy work categories; separate from organization departments |
| GET / POST | `/jobs/{id}/files`, `/requests/{id}/files` | Tenant-scoped file metadata/uploads |
| GET | `/files/{fileId}/download` | Authenticated download with Unicode-safe filename |
| GET | `/logs/job/{jobId}`, `/logs/user/{userId}` | Tenant-scoped activity logs |

Other implemented core routes include organizations, clubs, tenant detail/settings, invitations, system roles/permissions, module catalog, dashboard overview and audit logs. Consult running Swagger for their exact payloads and methods. Mail delivery is not configured; invitation creation returns a token for manual delivery.

Workspace feature access: disabled routes return 403 WORKSPACE_FEATURE_DISABLED: CODE. All five feature selections are independent. REQUESTS alone accepts/rejects requests without creating jobs. REPORTS only includes data from independently enabled services. Both /reports/data and workspace overview return empty arrays for disabled services. V26 backfills all features for existing tenants. Customer /auth/workspaces responses include moduleCodes for navigation and request loading.
# Мэдэгдэл, сануулга, экспорт

ERP-ийн `/api/v1/notifications` inbox/read/preferences болон `/api/v1/reports/export` CSV endpoint-ууд нэмэгдсэн. Tenant/recipient scope, хугацааны сануулга, request/response болон ашиглах заавар: [SUPPORT_SERVICES.md](../docs/SUPPORT_SERVICES.md).

## Хүсэлтийг ажил болгон зөвшөөрөх

`PATCH /api/v1/requests/{id}/accept` нь optional JSON body дэмжинэ: `{"assignedTo":123,"dueDate":"2026-11-10","jobDescription":"Ажлын тайлбар"}`. REQUESTS болон JOBS нээлттэй үед хүсэлтийг зөвшөөрөх, шинэ ажил үүсгэх/өмнөх холбогдсон ажлыг дахин ашиглах, ажилтан томилох, мэдэгдэл хадгалах нь нэг transaction-д хийгдэнэ. Алдаа гарвал шинэ өөрчлөлтүүд бүгд rollback болно. Хариуны хүсэлтийн DTO дахь `linkedJob` нь хадгалсан ажлыг агуулна. Хуучин body-гүй дуудлага ажиллана; JOBS хаалттай үед хүсэлтийг ажил үүсгэхгүй шийдвэрлэнэ. Frontend/backend-ийг хамтад нь шинэчилнэ.

