import { api } from './apiClient.js'

export const jobService = {
  list: api.tasks,
  assignees: api.jobAssignees,
  get: api.job,
  create: api.createTask,
  createBulk: api.createTasks,
  assign: api.assignJob,
  accept: api.acceptJob,
  updateStatus: api.updateTaskStatus,
  confirm: api.confirmJob,
  cancel: api.cancelJob,
  comment: api.commentJob,
  search: api.searchJobs,
  logs: api.logsForJob,
}
