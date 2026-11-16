-- Read-only review after V19. Run with a SELECT-only account against a restored copy first.
-- These are review candidates, not proof that a row belongs to a different tenant.
-- Current memberships may differ from historical ownership. Never auto-reassign from this report.

-- More than one candidate tenant makes the original inferred assignment ambiguous.
SELECT 'job' AS resource_type, j.id, j.tenant_id AS assigned_tenant,
       COALESCE(j.assigned_to,j.created_by) AS related_user,
       COUNT(DISTINCT m.tenant_id) AS active_membership_count,
       GROUP_CONCAT(DISTINCT m.tenant_id ORDER BY m.tenant_id) AS candidate_tenants
FROM jobs j LEFT JOIN iam_memberships m
  ON m.user_id=COALESCE(j.assigned_to,j.created_by) AND m.status='ACTIVE'
GROUP BY j.id,j.tenant_id,COALESCE(j.assigned_to,j.created_by)
HAVING COUNT(DISTINCT m.tenant_id)<>1 OR MAX(m.tenant_id)<>j.tenant_id;

SELECT 'request' AS resource_type, r.id, r.tenant_id AS assigned_tenant,
       r.requested_by AS related_user, COUNT(DISTINCT m.tenant_id) AS active_membership_count,
       GROUP_CONCAT(DISTINCT m.tenant_id ORDER BY m.tenant_id) AS candidate_tenants
FROM requests r LEFT JOIN iam_memberships m ON m.user_id=r.requested_by AND m.status='ACTIVE'
GROUP BY r.id,r.tenant_id,r.requested_by
HAVING COUNT(DISTINCT m.tenant_id)<>1 OR MAX(m.tenant_id)<>r.tenant_id;

-- Referenced rows must share a tenant, independently of changing memberships.
SELECT 'job_request' AS relation_type, j.id, j.tenant_id, r.tenant_id AS referenced_tenant
FROM jobs j JOIN requests r ON r.id=j.request_id WHERE j.tenant_id<>r.tenant_id
UNION ALL
SELECT 'job_category',j.id,j.tenant_id,d.tenant_id
FROM jobs j JOIN departments d ON d.id=j.department_id WHERE j.tenant_id<>d.tenant_id
UNION ALL
SELECT 'request_category',r.id,r.tenant_id,d.tenant_id
FROM requests r JOIN departments d ON d.id=r.department_id WHERE r.tenant_id<>d.tenant_id
UNION ALL
SELECT 'file_job',f.id,f.tenant_id,j.tenant_id
FROM job_files f JOIN jobs j ON j.id=f.job_id WHERE f.tenant_id<>j.tenant_id
UNION ALL
SELECT 'file_request',f.id,f.tenant_id,r.tenant_id
FROM job_files f JOIN requests r ON r.id=f.request_id WHERE f.tenant_id<>r.tenant_id;
