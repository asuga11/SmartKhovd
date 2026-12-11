// Production defaults to the Nginx same-origin proxy; explicit URLs remain supported.
// /v3/api-docs is the Swagger document path, not the API context path.

const configuredApiUrl =
  import.meta.env.VITE_API_URL ||
  (import.meta.env.PROD ? '/api/v1' : `${window.location.protocol}//${window.location.hostname}:8080/api/v1`)
const apiUrl = new URL(configuredApiUrl, window.location.origin)
const isLoopback = host => ['localhost', '127.0.0.1', '[::1]'].includes(host)
if (!import.meta.env.PROD && isLoopback(apiUrl.hostname) && !isLoopback(window.location.hostname)) {
  apiUrl.hostname = window.location.hostname
}
const BASE = apiUrl.toString().replace(/\/$/, '')
const ACCESS_KEY = 'token'
const REFRESH_KEY = 'refreshToken'
const WORKSPACE_KEY = 'activeWorkspaceId'
const PROFILE_KEY = 'currentUserProfile'
let refreshPromise = null
let sessionVersion = 0

const token = () => sessionStorage.getItem(ACCESS_KEY)
const requireSession = version => {
  if (version !== sessionVersion) throw new Error('Нэвтрэх төлөв өөрчлөгдсөн байна. Дахин оролдоно уу.')
}
const unwrap = payload => {
  if (payload?.success === false) throw new Error(payload.message || 'Хүсэлтийг боловсруулахад алдаа гарлаа.')
  return payload && Object.prototype.hasOwnProperty.call(payload, 'data') ? payload.data : payload
}

async function req(path, { method = 'GET', body, form, blob, retry = true, auth = true,
  workspaceId = sessionStorage.getItem(WORKSPACE_KEY), version = sessionVersion } = {}) {
  requireSession(version)
  const headers = {}
  const accessToken = token()
  if (auth && accessToken) headers.Authorization = 'Bearer ' + accessToken
  headers['X-Correlation-ID'] = globalThis.crypto?.randomUUID?.() || (Date.now()+'-'+Math.random().toString(16).slice(2))
  const usesActiveWorkspace = !path.startsWith('/auth/') && !path.startsWith('/workspaces')
  if (auth && workspaceId && usesActiveWorkspace) headers['X-Workspace-ID'] = workspaceId
  if (body) headers['Content-Type'] = 'application/json'
  let response
  try {
    response = await fetch(`${BASE}${path}`, {
      method,
      headers,
      body: form || (body && JSON.stringify(body)),
    })
  } catch {
    throw new Error('Серверт холбогдож чадсангүй. Интернэтийг болон backend-ийг шалгана уу.')
  }
  requireSession(version)

  const refreshablePath = !['/auth/login', '/auth/register', '/auth/refresh', '/auth/logout', '/auth/logout-all'].includes(path)
  if (response.status === 401 && auth && retry && refreshablePath) {
    // Another request may already have rotated the tokens while this one was in flight.
    if (token() && token() !== accessToken) {
      return req(path, { method, body, form, blob, retry: false, auth, workspaceId, version })
    }
    const refreshToken = sessionStorage.getItem(REFRESH_KEY)
    if (refreshToken) {
      try {
        if (!refreshPromise) {
          const operation = req('/auth/refresh', { method: 'POST', body: { refreshToken }, retry: false, auth: false })
            .then(refreshed => {
              requireSession(version)
              if (sessionStorage.getItem(REFRESH_KEY) !== refreshToken) throw new Error('Session changed')
              saveTokens(refreshed)
            })
            .finally(() => { if (refreshPromise === operation) refreshPromise = null })
          refreshPromise = operation
        }
        await refreshPromise
        requireSession(version)
      } catch {
        requireSession(version)
        if (sessionStorage.getItem(REFRESH_KEY) !== refreshToken) {
          throw new Error('Нэвтрэх төлөв өөрчлөгдсөн байна. Дахин оролдоно уу.')
        }
        clearTokens()
      }
      if (token()) return req(path, { method, body, form, blob, retry: false, auth, workspaceId, version })
    }
    clearTokens()
    location.reload()
    throw new Error('Нэвтрэх хугацаа дууссан байна. Дахин нэвтэрнэ үү.')
  }

  if (blob) {
    if (!response.ok) {
      const payload = await response.json().catch(() => null)
      throw Object.assign(new Error(payload?.message || `Алдаа гарлаа (${response.status})`), { status: response.status })
    }
    const data = await response.blob()
    requireSession(version)
    return data
  }
  const payload = response.status === 204 ? null : await response.json().catch(() => null)
  requireSession(version)
  if (!response.ok) throw Object.assign(new Error(payload?.message || `Алдаа гарлаа (${response.status})`), { status: response.status })
  return unwrap(payload)
}

function saveTokens(data = {}) {
  const payload = data?.data || data?.result || data
  const tokens = payload?.tokens || payload
  const accessToken = tokens?.accessToken || tokens?.access_token || tokens?.token || tokens?.jwt
  const refreshToken = tokens?.refreshToken || tokens?.refresh_token
  if (accessToken) sessionStorage.setItem(ACCESS_KEY, accessToken)
  if (refreshToken) sessionStorage.setItem(REFRESH_KEY, refreshToken)
}
function clearTokens() {
  sessionVersion += 1
  refreshPromise = null
  sessionStorage.removeItem(ACCESS_KEY)
  sessionStorage.removeItem(REFRESH_KEY)
  localStorage.removeItem(ACCESS_KEY)
  localStorage.removeItem(REFRESH_KEY)
  sessionStorage.removeItem(WORKSPACE_KEY)
  sessionStorage.removeItem(PROFILE_KEY)
}
const roleFromApi = role => {
  const value = String(role || '').trim().toLowerCase().replace(/^role_/, '')
  return ({ director: 'director', worker: 'worker', member: 'worker', supporter: 'supporter', moderator: 'moderator', admin: 'admin', employee: 'worker', staff: 'worker' })[value] || 'worker'
}
const normalizeUser = raw => {
  const user = raw?.user || raw || {}
  const lastName = user.lastName || user.surname || user.familyName || ''
  const firstName = user.firstName || user.givenName || (lastName ? user.name : '') || ''
  const fullName = user.fullName || user.displayName || [lastName, firstName].filter(Boolean).join(' ') || (user.name && !user.username ? user.name : '')
  const role = user.role || user.roles?.[0]?.authority || user.roles?.[0] || user.authorities?.[0]?.authority
  const apiRole = String(role || '').trim().replace(/^ROLE_/i, '').toUpperCase()
  return {
    ...user,
    id: user.id ?? user.userId,
    role: roleFromApi(role),
    apiRole,
    fullName,
    name: user.name || firstName || fullName,
    firstName,
    lastName,
    username: user.username || user.login || user.userName || '',
    phone: user.phone || user.phoneNumber || user.mobile || '',
    dept: user.departmentName || user.department?.name || user.dept || '',
    departmentId: user.departmentId ?? user.department?.id ?? null,
    email: user.email || user.emailAddress || '',
    position: user.position || user.jobTitle || user.title || '',
  }
}
const saveCurrentProfile = raw => {
  const user = normalizeUser(raw)
  if (user?.id || user?.fullName) sessionStorage.setItem(PROFILE_KEY, JSON.stringify(user))
  return user
}
const mergeCurrentProfile = raw => {
  let cached = null
  try { cached = JSON.parse(sessionStorage.getItem(PROFILE_KEY) || 'null') } catch {}
  const payload = raw?.user || raw || {}
  return { ...cached, ...payload, fullName: payload.fullName || payload.displayName || cached?.fullName || '', name: payload.name || cached?.name || '' }
}
const statusFromApi = status => {
  const s = String(status || '').toLowerCase().replaceAll('-', '_').replaceAll(' ', '_')
  if (['cancelled', 'canceled'].includes(s)) return 'cancelled'
  if (['done', 'completed', 'complete', 'finished', 'closed'].includes(s)) return 'done'
  if (['progress', 'in_progress', 'processing', 'accepted', 'active'].includes(s)) return 'progress'
  return 'new'
}
const normalizePublicUrl = value => {
  if (!value || typeof value !== 'string') return ''
  try {
    const url = new URL(value, window.location.origin)
    if (['localhost', '127.0.0.1', '[::1]'].includes(url.hostname) && !['localhost', '127.0.0.1', '[::1]'].includes(window.location.hostname)) {
      url.hostname = window.location.hostname
    }
    return url.toString()
  } catch {
    return value
  }
}
const normalizeFile = raw => ({
  ...raw,
  id: raw?.id,
  name: raw?.name || raw?.originalFileName || raw?.originalFilename || raw?.fileName || '',
  originalFileName: raw?.originalFileName || raw?.originalFilename || raw?.fileName || raw?.name || '',
  originalFilename: raw?.originalFilename || raw?.originalFileName || raw?.fileName || raw?.name || '',
  type: raw?.type || raw?.mimeType || raw?.contentType || '',
  mimeType: raw?.mimeType || raw?.type || raw?.contentType || '',
  size: raw?.size ?? raw?.fileSize ?? 0,
  fileSize: raw?.fileSize ?? raw?.size ?? 0,
  url: normalizePublicUrl(raw?.url || raw?.fileUrl || ''),
  fileUrl: normalizePublicUrl(raw?.fileUrl || raw?.url || ''),
})
const normalizeJob = raw => {
  raw = raw && typeof raw === 'object' ? raw : {}
  const assignee = raw.assignee && typeof raw.assignee === 'object' ? raw.assignee : raw.assignedUser || raw.worker || raw.user || {}
  const assignedTo = raw.assignedTo?.id
    ?? raw.assignedTo?.userId
    ?? raw.assignedTo
    ?? raw.assignedToId
    ?? raw.assigneeId
    ?? raw.assignedUserId
    ?? assignee.id
    ?? assignee.userId
    ?? (typeof raw.assignee === 'object' ? null : raw.assignee)
    ?? raw.userId
    ?? null
  return {
    ...raw,
    id: raw.id,
    code: raw.code || raw.jobCode || String(raw.id ?? ''),
    jobCode: raw.jobCode || raw.code || String(raw.id ?? ''),
    title: raw.title || raw.name || '',
    desc: raw.desc || raw.description || '',
    created: raw.created || raw.createdAt || raw.createdDate || '',
    due: raw.due || raw.dueDate || raw.deadline || '',
    departmentName: raw.departmentName || raw.department?.name || '',
    assignedTo,
    assignee: assignedTo,
    assignedToName: raw.assignedToName || assignee.fullName || assignee.name || '',
    status: statusFromApi(raw.status),
    accepted: Boolean(raw.accepted ?? raw.isAccepted ?? raw.acceptedAt) || ['progress', 'in_progress', 'active', 'accepted'].includes(String(raw.status || '').toLowerCase()),
    confirmed: Boolean(raw.confirmed ?? raw.isConfirmed ?? raw.confirmedAt),
    isPublic: raw.isPublic === true,
    workPlanId: raw.workPlanId ?? null,
    isImportant: raw.isImportant === true,
    files: (Array.isArray(raw.files) ? raw.files : []).map(normalizeFile),
  }
}
const normalizeDepartment = raw => {
  raw = raw && typeof raw === 'object' ? raw : {}
  return { ...raw, id: raw.id, code: raw.code || '', name: raw.name || raw.departmentName || '', description: raw.description || '', isActive: raw.isActive ?? true }
}
const normalizeRequest = raw => {
  raw = raw && typeof raw === 'object' ? raw : {}
  return ({
  ...raw,
  id: raw.id,
  from: raw.from ?? raw.requestedById ?? raw.userId ?? raw.createdById ?? raw.requester?.id ?? raw.user?.id,
  requesterName: raw.requesterName || raw.requestedByName || raw.requester?.fullName || raw.user?.fullName || '',
  requestCode: raw.requestCode || raw.code || '',
  linkedJob: raw.linkedJob ? normalizeJob(raw.linkedJob) : null,
  title: raw.title || raw.name || '',
  desc: raw.desc || raw.description || '',
  departmentName: raw.departmentName || raw.department?.name || '',
  departmentId: raw.departmentId ?? raw.department?.id ?? null,
  date: raw.date || raw.createdAt || raw.createdDate || '',
  file: raw.file || '',
  approved: ['accepted', 'approved'].includes(String(raw.status || '').toLowerCase()) || Boolean(raw.approved),
  rejected: ['rejected', 'declined'].includes(String(raw.status || '').toLowerCase()) || Boolean(raw.rejected),
  comments: (Array.isArray(raw.comments) ? raw.comments : []).map(c => typeof c === 'string' ? c : c.comment || c.text || ''),
  files: (Array.isArray(raw.files) ? raw.files : Array.isArray(raw.attachments) ? raw.attachments : []).map(normalizeFile),
  attachments: (Array.isArray(raw.attachments) ? raw.attachments : Array.isArray(raw.files) ? raw.files : []).map(normalizeFile),
  })
}
const list = data => {
  if (Array.isArray(data)) return data
  if (data && Array.isArray(data.content)) return data.content
  if (data && Array.isArray(data.items)) return data.items
  if (data && Array.isArray(data.results)) return data.results
  if (data?.data && Array.isArray(data.data)) return data.data
  return []
}
const query = params => {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => value != null && value !== '' && search.set(key, value))
  const text = search.toString()
  return text ? `?${text}` : ''
}

const signIn = async (path, username, password) => {
  clearTokens()
  const version = sessionVersion
  const result = await req(path, { method: 'POST', body: { username, password }, retry: false, auth: false })
  requireSession(version)
  saveTokens(result)
  return saveCurrentProfile(result.user || result)
}
const workspaceLogo = workspace => ({ ...workspace, logoUrl: workspace.logoUrl ? `${BASE}/workspaces/logos/${encodeURIComponent(workspace.logoUrl)}` : '' })

const jobCreateBody = body => {
  const title = String(body.title || '').trim()
  if (!title) throw new Error('Ажлын нэрийг оруулна уу.')
  const departmentId = Number(body.departmentId)
  const requestId = Number(body.requestId)
  const assignedTo = Number(body.assignedTo)
  return {
    title, isPublic: body.isPublic === true,
    ...(String(body.desc || '').trim() ? { description: String(body.desc).trim() } : {}),
    ...(Number.isSafeInteger(departmentId) && departmentId > 0 ? { departmentId } : {}),
    ...(Number.isSafeInteger(requestId) && requestId > 0 ? { requestId } : {}),
    ...(Number.isSafeInteger(assignedTo) && assignedTo > 0 ? { assignedTo } : {}),
    ...(body.dueDate ? { dueDate: body.dueDate } : {}),
  }
}

export const api = {
  notifications: ({ before, unreadOnly = false, limit = 30 } = {}) => req(`/notifications?${new URLSearchParams({ limit: String(limit), unreadOnly: String(unreadOnly), ...(before ? { before: String(before) } : {}) })}`),
  readNotification: id => req(`/notifications/${id}/read`, { method: 'PATCH' }),
  readAllNotifications: () => req('/notifications/read-all', { method: 'PATCH' }),
  notificationPreferences: () => req('/notifications/preferences'),
  saveNotificationPreferences: remindersEnabled => req('/notifications/preferences', { method: 'PUT', body: { remindersEnabled } }),
  exportReport: (type, from, to, status) => req(`/reports/export${query({ type, from, to, status })}`, { blob: true }),
  previewReport: (type, from, to, status) => req(`/reports/preview${query({ type, from, to, status })}`),
  token,
  activeWorkspaceId: () => sessionStorage.getItem(WORKSPACE_KEY),
  setActiveWorkspaceId: id => id ? sessionStorage.setItem(WORKSPACE_KEY, String(id)) : sessionStorage.removeItem(WORKSPACE_KEY),
  logout: () => { req('/auth/logout', { method: 'POST' }).catch(() => {}); clearTokens() },
  
  login: (username, password) => signIn('/auth/login', username, password),
  loginAdmin: (username, password) => signIn('/auth/admin/login', username, password),
  loginErp: (username, password) => signIn('/auth/erp/login', username, password),
  changePassword: async (currentPassword, newPassword) => {
    const version = sessionVersion
    const result = await req('/auth/change-password', {
      method: 'POST', body: { currentPassword, newPassword }, workspaceId: null, retry: false,
    })
    requireSession(version)
    sessionVersion += 1
    refreshPromise = null
    saveTokens(result)
    return true
  },
  platformOverview: () => req('/platform/overview', { workspaceId: null }),
  platformModules: async () => list(await req('/platform/modules', { workspaceId: null })),
  platformWorkspaceModules: async id => list(await req(`/platform/workspaces/${id}/modules`, { workspaceId: null })),
  setWorkspaceMeetingsEnabled: (id, enabled) => req(`/platform/workspaces/${id}/modules/meetings`, {
    method: 'PUT', body: { enabled }, workspaceId: null,
  }),
  platformWorkspaces: async () => list(await req('/platform/workspaces', { workspaceId: null })).map(workspaceLogo),
  platformUsers: async (workspaceId = null) => list(await req('/platform/users', { workspaceId })).map(normalizeUser),
  createPlatformUser: async (workspaceId, body) => normalizeUser(await req('/platform/users', { method: 'POST', body, workspaceId })),
  updatePlatformUser: async (id, body) => normalizeUser(await req(`/platform/users/${id}`, { method: 'PUT', body, workspaceId: null })),
  deletePlatformUser: id => req(`/platform/users/${id}`, { method: 'DELETE', workspaceId: null }),
  createPlatformWorkspace: async (body, logoFile) => {
    const form = new FormData()
    form.append('workspace', new Blob([JSON.stringify(body)], { type: 'application/json' }))
    form.append('logo', logoFile)
    return workspaceLogo(await req('/platform/workspaces', { method: 'POST', form, workspaceId: null }))
  },
  deletePlatformWorkspace: id => req(`/platform/workspaces/${id}`, { method: 'DELETE', workspaceId: null }),
  register: async ({ fullName, email, password }) => {
    clearTokens()
    const version = sessionVersion
    const result = await req('/auth/register', { method: 'POST', body: { fullName, email, password }, retry: false, auth: false })
    requireSession(version)
    saveTokens(result)
    return saveCurrentProfile(result.user || { fullName, email })
  },
  me: async () => saveCurrentProfile(mergeCurrentProfile(await req('/auth/me'))),

  workspaces: async () => list(await req('/auth/workspaces')).map(workspaceLogo),
  
  switchWorkspace: async id => {
    const workspace = await req('/auth/switch-workspace', { method: 'POST', body: { tenantId: Number(id) } })
    return { ...workspace, logoUrl: workspace.logoUrl ? `${BASE}/workspaces/logos/${encodeURIComponent(workspace.logoUrl)}` : '' }
  },

  workspaceMembers: async id => list(await req(`/workspaces/${id}/members`)),
  myEmployment: id => req(`/workspaces/${id}/members/me/employment`),
  memberProfiles: async id => list(await req(`/workspaces/${id}/members/profiles`)).map(normalizeUser),
  updateMemberProfile: (workspaceId, userId, body) => req(`/workspaces/${workspaceId}/members/${userId}/profile`, { method: 'PUT', body }),
  organizationDepartments: async id => list(await req(`/workspaces/${id}/departments`)),
  departmentManagers: async id => list(await req(`/workspaces/${id}/departments/managers`)),
  meetings: id => req(`/workspaces/${id}/meetings`),
  meeting: (id, meetingId) => req(`/workspaces/${id}/meetings/${meetingId}`),
  createMeeting: (id, body) => req(`/workspaces/${id}/meetings`, { method: 'POST', body }),
  meetingParticipantOptions: id => req(`/workspaces/${id}/meetings/participant-options`),
  updateMeeting: (id, meetingId, body) => req(`/workspaces/${id}/meetings/${meetingId}`, { method: 'PUT', body }),
  meetingMinutes: (id, meetingId) => req(`/workspaces/${id}/meetings/${meetingId}/minutes`),
  assignMeetingRecorder: (id, meetingId, userId, revision) => req(`/workspaces/${id}/meetings/${meetingId}/minutes/recorder`, { method: 'PUT', body: { userId, revision } }),
  saveMeetingMinutes: (id, meetingId, body) => req(`/workspaces/${id}/meetings/${meetingId}/minutes`, { method: 'PUT', body }),
  meetingPolls: (id, meetingId) => req(`/workspaces/${id}/meetings/${meetingId}/polls`),
  openMeetingPoll: (id, meetingId, body) => req(`/workspaces/${id}/meetings/${meetingId}/polls`, { method: 'POST', body }),
  closeMeetingPoll: (id, meetingId, pollId) => req(`/workspaces/${id}/meetings/${meetingId}/polls/${pollId}/close`, { method: 'POST' }),
  voteMeetingPoll: (id, meetingId, pollId, optionNumber) => req(`/workspaces/${id}/meetings/${meetingId}/polls/${pollId}/vote`, { method: 'POST', body: { optionNumber } }),
  openMeetingAttendance: (id, meetingId, minutes) => req(`/workspaces/${id}/meetings/${meetingId}/attendance/open`, { method: 'POST', body: { minutes } }),
  closeMeetingAttendance: (id, meetingId) => req(`/workspaces/${id}/meetings/${meetingId}/attendance/close`, { method: 'POST' }),
  meetingAttendance: (id, meetingId) => req(`/workspaces/${id}/meetings/${meetingId}/attendance`),
  meetingQr: (id, meetingId) => req(`/workspaces/${id}/meetings/${meetingId}/attendance/qr?${new URLSearchParams({ origin: window.location.origin })}`, { blob: true }),
  previewMeetingCheckIn: (id, meetingId, token) => req(`/workspaces/${id}/meetings/${meetingId}/attendance/preview`, { method: 'POST', body: { token } }),
  checkInToMeeting: (id, meetingId, token) => req(`/workspaces/${id}/meetings/${meetingId}/attendance/check-in`, { method: 'POST', body: { token } }),
  reportData: async () => {
    const result = await req('/reports/data')
    return { jobs: list(result.jobs).map(normalizeJob), requests: list(result.requests).map(normalizeRequest) }
  },
  organizationOverview: async (id, departmentId) => {
    const result = await req(`/workspaces/${id}/overview${query({ departmentId })}`)
    return { ...result, jobs: list(result.jobs).map(normalizeJob), requests: list(result.requests).map(normalizeRequest) }
  },
  createOrganizationDepartment: (id, body) => req(`/workspaces/${id}/departments`, { method: 'POST', body }),
  updateOrganizationDepartment: (id, departmentId, body) => req(`/workspaces/${id}/departments/${departmentId}`, { method: 'PUT', body }),
  deleteOrganizationDepartment: (id, departmentId) => req(`/workspaces/${id}/departments/${departmentId}`, { method: 'DELETE' }),
  createWorkspaceMember: (id, body) => req(`/workspaces/${id}/members/new`, { method: 'POST', body }),

  removeWorkspaceMember: (id, userId) => req(`/workspaces/${id}/members/${userId}`, { method: 'DELETE' }),

  tasks: async (mine = false, dates = {}) => list(await req(mine ? `/jobs/my${query(dates)}` : '/jobs')).map(normalizeJob),
  job: async id => normalizeJob(await req(`/jobs/${id}`)),
  jobAssignees: async () => list(await req('/jobs/assignees')).map(member => ({ ...member, id: member.userId, membershipRole: member.role, role: 'worker' })),
  
  searchJobs: async params => list(await req(`/jobs/search${query(params)}`)).map(normalizeJob),
  createTask: async body => {
    return normalizeJob(await req('/jobs', { method: 'POST', body: jobCreateBody(body) }))
  },
  createTasks: async body => {
    const ids = values => [...new Set((values || []).map(Number))]
    const assignedUserIds = ids(body.assignedUserIds), assignedDepartmentIds = ids(body.assignedDepartmentIds)
    if ([...assignedUserIds, ...assignedDepartmentIds].some(id => !Number.isSafeInteger(id) || id <= 0))
      throw new Error('Хариуцах хэлтэс, гишүүдийн сонголт буруу байна.')
    if (!assignedUserIds.length && !assignedDepartmentIds.length) throw new Error('Хариуцах хэлтэс эсвэл гишүүдээ сонгоно уу.')
    return list(await req('/jobs/bulk', { method: 'POST', body: { job: jobCreateBody(body), assignedUserIds, assignedDepartmentIds } })).map(normalizeJob)
  },
  workPlans: async () => list(await req('/work-plans')).map(plan => ({ ...plan, tasks: list(plan.tasks).map(normalizeJob) })),
  createWorkPlan: async body => {
    const result = await req('/work-plans', { method: 'POST', body: {
      title: String(body.title || '').trim(),
      tasks: (body.tasks || []).map(task => ({
        title: String(task.title || '').trim(),
        ...(String(task.desc || '').trim() ? { description: String(task.desc).trim() } : {}),
        ...(task.departmentId ? { departmentId: Number(task.departmentId) } : {}),
        ...(task.assignedTo ? { assignedTo: Number(task.assignedTo) } : {}),
        ...(task.dueDate ? { dueDate: task.dueDate } : {}),
        isImportant: task.isImportant === true,
      })),
    } })
    return { ...result, tasks: list(result?.tasks).map(normalizeJob) }
  },
  assignJob: (id, assignedTo) => {
    const userId = Number(assignedTo)
    if (!Number.isSafeInteger(userId) || userId <= 0) throw new Error('Ажилтан сонгоно уу.')
    return req(`/jobs/${id}/assign`, {
      method: 'PATCH',
      body: { assignedTo: userId },
    }).then(normalizeJob)
  },
  acceptJob: async id => normalizeJob(await req(`/jobs/${id}/accept`, { method: 'PATCH' })),
  commentJob: (id, comment) => req(`/jobs/${id}/comments`, { method: 'POST', body: { comment: comment.trim() } }),
  updateTaskStatus: async (id, status, note) => normalizeJob(await req(`/jobs/${id}/status`, {
    method: 'PATCH', body: { status: ({ done: 'COMPLETED', progress: 'IN_PROGRESS', cancelled: 'CANCELLED' })[status] || 'NEW', note },
  })),
  confirmJob: async id => normalizeJob(await req(`/jobs/${id}/confirm`, { method: 'PATCH' })),
  cancelJob: async (id, reason) => normalizeJob(await req(`/jobs/${id}/cancel`, { method: 'PATCH', body: { reason } })),
  upload: async (id, file) => {
    const scope = { workspaceId: sessionStorage.getItem(WORKSPACE_KEY), version: sessionVersion }
    const form = new FormData()
    form.append('file', file)
    await req(`/jobs/${id}/files`, { ...scope, method: 'POST', form })
    const [job, files] = await Promise.all([req(`/jobs/${id}`, scope), req(`/jobs/${id}/files`, scope)])
    return { ...normalizeJob(job), files: list(files) }
  },
  uploadRequestFile: async (id, file) => {
    const scope = { workspaceId: sessionStorage.getItem(WORKSPACE_KEY), version: sessionVersion }
    const form = new FormData()
    form.append('file', file)
    await req(`/requests/${id}/files`, { ...scope, method: 'POST', form })
    const [request, files] = await Promise.all([req(`/requests/${id}`, scope), req(`/requests/${id}/files`, scope)])
    return { ...normalizeRequest(request), files: list(files) }
  },
  requestFiles: async id => list(await req(`/requests/${id}/files`)),
  files: async id => list(await req(`/jobs/${id}/files`)),
  downloadFile: async (id, filename) => {
    const blob = await req(`/files/${id}/download`, { blob: true })
    const url = URL.createObjectURL(blob)
    const safeName = String(filename || `file-${id}`).replaceAll('\\', '/').split('/').pop().replace(/[\r\n]/g, '_')
    const link = Object.assign(document.createElement('a'), { href: url, download: safeName || `file-${id}` })
    document.body.appendChild(link)
    link.click()
    link.remove()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
  },
  previewFile: async id => URL.createObjectURL(await req(`/files/${id}/download`, { blob: true })),

  requests: async () => list(await req('/requests')).map(normalizeRequest),
  request: async id => normalizeRequest(await req(`/requests/${id}`)),
  sendRequest: async body => {
    const title = String(body.title || '').trim()
    if (!title) throw new Error('Хүсэлтийн нэрийг оруулна уу.')
    const description = String(body.desc || '').trim()
    const departmentId = Number(body.departmentId)
    return normalizeRequest(await req('/requests', { method: 'POST', body: {
      title,
      ...(description ? { description } : {}),
      ...(Number.isSafeInteger(departmentId) && departmentId > 0 ? { departmentId } : {}),
    } }))
  },
  comment: (id, comment) => req(`/requests/${id}/comments`, { method: 'POST', body: { comment } }).then(() => true),
  acceptRequest: async (id, body) => normalizeRequest(await req(`/requests/${id}/accept`, { method: 'PATCH', body })),
  rejectRequest: async id => normalizeRequest(await req(`/requests/${id}/reject`, { method: 'PATCH' })),
  departments: async () => list(await req('/departments')).map(normalizeDepartment),
  department: async id => normalizeDepartment(await req(`/departments/${id}`)),
  createDepartment: async body => normalizeDepartment(await req('/departments', { method: 'POST', body })),
  updateDepartment: async (id, body) => normalizeDepartment(await req(`/departments/${id}`, { method: 'PUT', body })),
  deleteDepartment: id => req(`/departments/${id}`, { method: 'DELETE' }),
  logsForJob: id => req(`/logs/job/${id}`),

}
