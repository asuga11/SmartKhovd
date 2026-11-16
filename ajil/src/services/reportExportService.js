import { api } from './apiClient.js'

export const reportExportService = {
  preview: (type, from, to, status) => api.previewReport(type, from, to, status),
  async download(type, from, to, status) {
    const workspace = api.activeWorkspaceId()
    const blob = await api.exportReport(type, from, to, status)
    if (workspace !== api.activeWorkspaceId()) throw new Error('Ажлын орчин өөрчлөгдсөн байна. Тайлангаа дахин татна уу.')
    const url = URL.createObjectURL(blob)
    try {
      const link = Object.assign(document.createElement('a'), { href: url, download: `${type}-${from}-${to}${status ? `-${status.toLowerCase()}` : ''}.csv` })
      document.body.appendChild(link)
      link.click()
      link.remove()
    } finally { setTimeout(() => URL.revokeObjectURL(url), 1000) }
  },
}
