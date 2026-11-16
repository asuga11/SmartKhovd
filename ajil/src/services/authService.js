import { api } from './apiClient.js'

export const authService = {
  token: api.token,
  login: api.login,
  loginAdmin: api.loginAdmin,
  loginErp: api.loginErp,
  register: api.register,
  me: api.me,
  logout: api.logout,
}
