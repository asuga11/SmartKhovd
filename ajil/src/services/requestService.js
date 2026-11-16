import { api } from './apiClient.js'

export const requestService = {
  list: api.requests,
  get: api.request,
  create: api.sendRequest,
  comment: api.comment,
  accept: api.acceptRequest,
  reject: api.rejectRequest,
}
