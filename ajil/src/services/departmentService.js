import { api } from './apiClient.js'

export const departmentService = {
  list: api.departments,
  get: api.department,
  create: api.createDepartment,
  update: api.updateDepartment,
  remove: api.deleteDepartment,
}
