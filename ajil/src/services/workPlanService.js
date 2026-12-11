import { api } from './apiClient.js'

export const workPlanService = {
  list: api.workPlans,
  create: api.createWorkPlan,
}
