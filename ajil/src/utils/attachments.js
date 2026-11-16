export const ATTACHMENT_EXTENSIONS = ['jpg', 'jpeg', 'png', 'gif', 'webp', 'pdf', 'doc', 'docx', 'xls', 'xlsx', 'csv', 'ppt', 'pptx', 'txt']
export const ATTACHMENT_ACCEPT = ATTACHMENT_EXTENSIONS.map(extension => `.${extension}`).join(',')
export const ATTACHMENT_HINT = 'Зураг, PDF, Word, Excel (.xls, .xlsx), CSV, PowerPoint, TXT · Нэг файл 20 MB хүртэл'
