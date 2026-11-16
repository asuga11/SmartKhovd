const tabs = new Set(['home', 'tasks', 'req', 'hist', 'users', 'catalog', 'members', 'organization-departments', 'organization-overview', 'notifications', 'reports', 'meetings', 'me', 'login'])

export function isAppRoute(hash) {
  const [section] = hash.replace(/^#\/?/, '').split('/')
  return section === 'erp' || section === 'admin' || section === 'workspaces' || tabs.has(section)
}

export function parseRoute(hash = '') {
  const parts = String(hash).replace(/^#\/?/, '').split('/')
  if (parts[0] === 'admin') {
    const page = parts[1] === 'admins' ? 'users' : ['home', 'workspaces', 'users', 'profile', 'login'].includes(parts[1]) ? parts[1] : 'home'
    return { tab: `admin-${page}`, jobId: null }
  }
  if (parts[0] === 'erp') parts.shift()
  const [section, value] = parts
  const tab = section === 'workspaces' ? 'admin-workspaces' : tabs.has(section) ? section : 'home'
  if (tab === 'meetings' && parts.length === 4) {
    const [, workspaceId, meetingId, token] = parts
    const id = /^[1-9]\d{0,18}$/
    const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/
    if (id.test(workspaceId) && id.test(meetingId) && uuid.test(token)) {
      return { tab, jobId: null, meetingScan: { workspaceId, meetingId, token } }
    }
  }
  let jobId = null
  if (tab === 'tasks' && value) {
    try {
      const decoded = decodeURIComponent(value)
      if (/^[1-9]\d*$/.test(decoded)) jobId = decoded
    } catch { /* An invalid link opens the task list. */ }
  }
  return { tab, jobId }
}
