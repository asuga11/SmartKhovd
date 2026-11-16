import { api } from './apiClient.js'

export const workspaceService = {
  list: api.workspaces,
  switchTo: api.switchWorkspace,
  activeId: api.activeWorkspaceId,
  setActiveId: api.setActiveWorkspaceId,
  members: api.workspaceMembers,
  departments: api.organizationDepartments,
  reportData: api.reportData,
}
