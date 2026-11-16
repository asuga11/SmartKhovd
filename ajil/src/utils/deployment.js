export const PRODUCTION_HOST = '167.86.123.165'

export const isAllowedDeploymentHost = (hostname, production, allowedHost = PRODUCTION_HOST) =>
  !production || hostname === allowedHost
