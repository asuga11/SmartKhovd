import { api } from './apiClient.js'

export const fileService = {
  uploadToJob: api.upload,
  listForJob: api.files,
  uploadToRequest: api.uploadRequestFile,
  listForRequest: api.requestFiles,
  download: api.downloadFile,
  preview: api.previewFile,
}
