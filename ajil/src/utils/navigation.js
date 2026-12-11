import { hasFeature } from './workspaceFeatures.js'

const NAV = {
  director: [['home', 'Тойм', 'home'], ['tasks', 'Ажил', 'tasks'], ['req', 'Хүсэлт', 'req'], ['me', 'Профайл', 'me']],
  worker: [['home', 'Тойм', 'home'], ['tasks', 'Ажил', 'tasks'], ['hist', 'Түүх', 'hist'], ['me', 'Профайл', 'me']],
  supporter: [['home', 'Тойм', 'home'], ['req', 'Хүсэлт', 'req'], ['tasks', 'Ажил', 'tasks'], ['hist', 'Түүх', 'hist'], ['me', 'Профайл', 'me']],
  moderator: [['home', 'Тойм', 'home'], ['tasks', 'Ажил', 'tasks'], ['me', 'Профайл', 'me']],
  admin: [['admin-home', 'Хяналтын самбар', 'home'], ['admin-workspaces', 'Байгууллагууд', 'tasks'], ['admin-users', 'Хэрэглэгчид', 'users'], ['admin-profile', 'Админ профайл', 'me']],
}
const MANAGER_ROLES = ['ORG_OWNER', 'ORG_ADMIN', 'CLUB_OWNER', 'CLUB_ADMIN', 'PLATFORM_ADMIN', 'SUPER_ADMIN']

export const isPlatformAccount = user =>
  String(user?.apiRole || user?.role || '').replace(/^ROLE_/i, '').toUpperCase() === 'ADMIN'

export const entryTabFor = (user, currentTab = 'home', freshLogin = false) => {
  if (isPlatformAccount(user)) return !freshLogin && currentTab.startsWith('admin-') && currentTab !== 'admin-login' ? currentTab : 'admin-home'
  if (freshLogin || ['login', 'catalog', 'users'].includes(currentTab) || currentTab.startsWith('admin-')) return 'home'
  return currentTab
}

export const visibleNavigation = (user, items = []) => isPlatformAccount(user) ? items : items.filter(([key]) =>
  !key.startsWith('admin-') && !['workspaces', 'catalog'].includes(key))

export const canManageMembers = (role, membershipRole, isPlatformAdmin = false) =>
  ['admin', 'director'].includes(String(role || '').trim().toLowerCase())
  || isPlatformAdmin
  || MANAGER_ROLES.includes(String(membershipRole || '').trim().toUpperCase())

export const canUseMembersPage = (user, workspace) => {
  if (!user || !workspace?.id || isPlatformAccount(user) || !hasFeature(workspace.moduleCodes, 'MEMBERS')) return false
  const type = String(workspace.type || '').trim().toUpperCase()
  if (!['ORGANIZATION', 'CLUB'].includes(type)) return false
  const normalizeRole = value => String(value || '').trim().toUpperCase().replace(/^ROLE_/, '')
  const membership = normalizeRole(workspace.role)
  const prefix = type === 'CLUB' ? 'CLUB' : 'ORG'
  const workRole = normalizeRole(workspace.workRole ?? user.apiRole ?? user.role)
  return [`${prefix}_OWNER`, `${prefix}_ADMIN`].includes(membership) || workRole === 'DIRECTOR'
}

export const navFor = (role, membershipRole, isPlatformAdmin = false, workspaceType, moduleCodes) => {
  if (role === 'admin' || isPlatformAdmin) return NAV.admin.map(item => [...item])
  const items = [...(NAV[role] || NAV.worker)]
  if (hasFeature(moduleCodes, 'JOBS') || hasFeature(moduleCodes, 'REQUESTS') || moduleCodes?.includes('MEETINGS')) items.splice(items.length - 1, 0, ['notifications', 'Мэдэгдэл', 'bell'])
  if (hasFeature(moduleCodes, 'REPORTS')) items.splice(items.length - 1, 0, ['reports', 'Тайлан', 'dl'])
  if (Array.isArray(moduleCodes) && hasFeature(moduleCodes, 'MEETINGS')) items.splice(items.length - 1, 0, ['meetings', 'Хурал', 'calendar'])
  items.splice(1, 0, ['organization-departments', 'Хэлтсүүд', 'tasks'])
  if (role === 'director' || role === 'supporter') {
    items.splice(Math.max(1, items.findIndex(([key]) => key === 'tasks') + 1), 0, ['work-plans', 'Төлөвлөгөө', 'calendar'])
  }

  if (canManageMembers(role, membershipRole, isPlatformAdmin)) {
    const extras = [['members', 'Гишүүд', 'users']]
    if (workspaceType === 'ORGANIZATION') extras.push(['organization-overview', 'Байгууллагын хяналт', 'home'])
    const insertAt = Math.min(1, items.length)
    items.splice(insertAt, 0, ...extras)
  }

  const features = { tasks: 'JOBS', hist: 'JOBS', 'work-plans': 'JOBS', req: 'REQUESTS', members: 'MEMBERS', 'organization-departments': 'DEPARTMENTS', 'organization-overview': 'REPORTS' }
  return items.filter(([key]) => !features[key] || hasFeature(moduleCodes, features[key]))
    .map(item => item[0] === 'home' && !hasFeature(moduleCodes, 'REPORTS') ? ['home', 'Эхлэл', item[2]] : item)
}

export const titlesFor = role => ({
  meetings: ['Хурал', 'Хурлын тов, хэлэлцэх асуудал болон ирц.'],
  notifications: ['Мэдэгдэл', 'Ажил, хүсэлт болон хугацааны сануулга.'],
  reports: ['Тайлан', 'Хугацаа, төлөвөөр шүүж тайлангаа шалган татна.'],
  home: ['Ажлын тойм', 'Өдөр тутмын ажил, хүсэлт болон гүйцэтгэлээ эндээс хянана.'],
  tasks: [role === 'moderator' ? 'Ажлын ангилал' : role === 'director' ? 'Ажлын хяналт' : 'Миний ажлууд', role === 'moderator' ? 'Ангиллыг эндээс удирдана.' : 'Ажлын код, нэр болон бүртгэсэн огноогоор хайна.'],
  'work-plans': ['Ажлын төлөвлөгөө', 'Төлөвлөсөн ажлуудаа хариуцах хүн, хугацаатай нь үүсгэнэ.'],
  req: ['Хүсэлт', role === 'director' ? 'Ирсэн хүсэлтэд сэтгэгдэл үлдээж, зөвшөөрнө.' : 'Удирдлагад хүсэлт илгээж, хариуг нь харна.'],
  hist: ['Хийсэн ажлын түүх', 'Дууссан ажлууд.'], users: ['Хэрэглэгч', 'Хэрэглэгч үүсгэх, мэдээллийг засах.'], catalog: ['Нэгжүүд', 'Байгууллага, клуб үүсгэж гишүүнчлэлээ удирдана.'], me: ['Профайл', 'Таны хувийн мэдээлэл.'],
  members: ['Гишүүд', 'Өөрийн байгууллага, клубийн гишүүдийн мэдээлэл, эрх болон харьяаллыг удирдана.'],
  'organization-departments': ['Хэлтсүүд', 'Өөрийн ажлын орчны хэлтсүүд.'],
  'organization-overview': ['Байгууллагын хяналт', 'Хэлтсээ сонгож ажилтан, ажил, хүсэлт болон гүйцэтгэлийг хянана.'],
})
