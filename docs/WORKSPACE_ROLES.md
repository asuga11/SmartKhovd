# Workspace work roles

V28 adds `iam_memberships.work_role`. MySQL backfills each existing membership once from its user's non-admin account role. A work role can never be ADMIN. H2 fixtures create their work roles explicitly because Hibernate creates legacy users after Flyway in that test profile.

| Action | Work role / condition |
|---|---|
| List/read jobs, requests and categories | Active membership; corresponding service enabled |
| Create/assign jobs, list assignees | DIRECTOR or SUPPORTER |
| Accept/change job status | Assigned active member; job state rules still apply |
| Confirm completed job | DIRECTOR |
| Create request | SUPPORTER |
| Accept/reject request | DIRECTOR |
| Create/edit work categories | DIRECTOR or MODERATOR |
| Delete work categories | MODERATOR |
| Upload job attachment | DIRECTOR/SUPPORTER or assigned member |
| Manage members and organization departments | Active owner/admin membership or DIRECTOR work role in that workspace |

Platform ADMIN remains a separate account identity and cannot operate customer ERP APIs. Workspace owner/admin membership and work role are independent: managing membership does not automatically change the job-confirmation role. Assigning a department manager also does not grant work authority.

For ERP requests the tenant filter obtains the current membership's work role and supplies it to existing HTTP/method authorization, including the legacy single-workspace inference path. It restores the previous authentication and clears tenant context when the request exits. Workspace-ID paths that bypass tenant-header selection authorize the actor against their URL workspace at service level.

`GET /auth/workspaces` and `POST /auth/switch-workspace` expose `workRole`. The frontend derives its ERP identity/menu from that field, independently of the account's initial role. Missing/invalid work roles cannot grant management privileges.

Member profile `role` now reads/writes only the selected membership's work role. Name, username, email, phone and password remain shared account fields. Status and expiry remain membership fields. Account edits in the platform admin API do not overwrite work roles in existing memberships. New provisioned memberships start from the account's initial role; invitations start from MEMBER, including reactivation. Editing a membership takes effect at the next API request, without relying on token expiry; sign in again to refresh menu state.

Deploy current backend/frontend together. V28 is forward-only. Rolling back application code requires a compatibility review; do not remove work_role from a live database to revert the UI.
