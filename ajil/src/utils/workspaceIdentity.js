const WORK_ROLES = new Set(['DIRECTOR', 'WORKER', 'SUPPORTER', 'MODERATOR', 'MEMBER'])

export function workspaceIdentity(user, workspace) {
  if (String(user.apiRole || user.role).toUpperCase() === 'ADMIN') return user
  const role = WORK_ROLES.has(workspace?.workRole) ? workspace.workRole : 'MEMBER'
  return { ...user, apiRole: role, role: role === 'MEMBER' ? 'worker' : role.toLowerCase() }
}
